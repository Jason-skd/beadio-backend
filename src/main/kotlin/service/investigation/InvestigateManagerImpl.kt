package service.investigation

import domain.SupportedSite
import infrastructure.persistent.PlanFile
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import mu.KLogger
import mu.KotlinLogging
import util.state.LoggingStateMachine

class InvestigateManagerImpl(
    private val siteInvestigators: Map<SupportedSite, SiteInvestigator>,
    private val planFile: PlanFile,
    private val totalVideos: Int
) : InvestigateManager, LoggingStateMachine<InvestigationState>(InvestigationState.Idle) {

    companion object {
        const val SAVE_INTERVAL_MS = 30_000L
    }

    override val logger: KLogger = KotlinLogging.logger {}

    override fun start(): Result<Unit> {
        requireState<InvestigationState.Idle>().getOrElse { return Result.failure(it) }

        transitionTo(InvestigationState.Investigating(0, totalVideos))

        // 启动所有 site investigator
        siteInvestigators.values.forEach { it.start() }

        // 启动监控协程
        monitorAllSites()

        return Result.success(Unit)
    }

    private fun monitorAllSites() {
        scope.launch {
            try {
                val monitorJobs = siteInvestigators.values.map { investigator ->
                    launch { monitorSite(investigator) }
                }

                val saveJob = launch {
                    while (isActive) {
                        delay(SAVE_INTERVAL_MS)
                        savePlan()
                    }
                }

                monitorJobs.joinAll()
                saveJob.cancel()

                if (state.value !is InvestigationState.Failed) {
                    savePlan()
                    transitionTo(InvestigationState.Completed)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                transitionTo(InvestigationState.Failed(e))
            }
        }
    }

    private suspend fun monitorSite(investigator: SiteInvestigator) {
        investigator.state.first { state -> handleSiteState(state) }
    }

    private suspend fun handleSiteState(state: SiteInvestigationState): Boolean {
        return when (state) {
            is SiteInvestigationState.Investigating -> {
                updateAggregatedProgress()
                false
            }

            is SiteInvestigationState.Completed -> {
                updateAggregatedProgress()
                true
            }

            is SiteInvestigationState.Failed -> {
                for (investigator in siteInvestigators.values) {
                    investigator.close()
                }
                savePlan()
                transitionTo(InvestigationState.Failed(state.exception))
                true
            }

            else -> false
        }
    }

    override suspend fun onCleanup() {
        savePlan()
        for (investigator in siteInvestigators.values) {
            investigator.close()
        }
    }

    private fun updateAggregatedProgress() {
        var completed = 0
        for ((_, investigator) in siteInvestigators) {
            when (val siteState = investigator.state.value) {
                is SiteInvestigationState.Investigating -> completed += siteState.completed
                is SiteInvestigationState.Completed -> completed += siteState.results.values.sumOf { it.size }
                is SiteInvestigationState.Failed -> completed += siteState.results.values.sumOf { it.size }
                else -> {}
            }
        }
        transitionTo(InvestigationState.Investigating(completed, totalVideos))
    }

    private fun savePlan(): Result<Unit> {
        return planFile.update { currentPlan ->
            val siteStates = siteInvestigators.mapValues { it.value.state.value }
            val updatedSites = currentPlan.sites.toMutableMap()

            siteStates.forEach { (site, siteState) ->
                updateSiteWithResults(site, siteState, updatedSites)
            }

            currentPlan.copy(sites = updatedSites)
        }.onFailure { exception ->
            logger.error(exception) { "Failed to save plan: ${exception.message}" }
        }
    }

    private fun updateSiteWithResults(
        site: SupportedSite,
        siteState: SiteInvestigationState,
        updatedSites: MutableMap<SupportedSite, Map<String, domain.Course>>
    ) {
        val results = when (siteState) {
            is SiteInvestigationState.Investigating -> siteState.results
            is SiteInvestigationState.Completed -> siteState.results
            is SiteInvestigationState.Failed -> siteState.results
            SiteInvestigationState.Idle -> return
        }

        results.forEach { (courseName, videos) ->
            updateCourseVideos(site, courseName, videos, updatedSites)
        }
    }

    private fun updateCourseVideos(
        site: SupportedSite,
        courseName: String,
        videos: Map<String, infrastructure.investigator.VideoData>,
        updatedSites: MutableMap<SupportedSite, Map<String, domain.Course>>
    ) {
        val existingCourseMap = updatedSites[site] ?: return
        val existingCourse = existingCourseMap[courseName] ?: return

        val updatedVideos = existingCourse.videos.toMutableMap()
        videos.forEach { (videoName, videoData) ->
            updatedVideos[videoName]?.let { existingVideo ->
                updatedVideos[videoName] = existingVideo.copy(
                    finished = videoData.finished,
                    duration = videoData.duration,
                    watched = videoData.watched
                )
            }
        }

        val updatedCourse = existingCourse.copy(videos = updatedVideos)
        updatedSites[site] = existingCourseMap + (courseName to updatedCourse)
    }
}
