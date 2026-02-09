package service.investigation

import domain.Plan
import infrastructure.persistent.PlanFile
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import mu.KLogger
import mu.KotlinLogging
import util.state.AbstractStateMachine

/**
 * InvestigateManager 实现
 * 协调多个 SiteInvestigator，聚合进度，定期保存
 *
 * 通过 InvestigateManagerFactory.create() 创建
 */
class InvestigateManagerImpl(
    private val siteInvestigators: Map<String, SiteInvestigator>,
    private val planFile: PlanFile,
    private val totalVideos: Int
) : InvestigateManager, AbstractStateMachine<InvestigationState>(InvestigationState.Idle) {

    companion object {
        const val SAVE_INTERVAL_MS = 30_000L
    }

    override val logger: KLogger = KotlinLogging.logger {}

    private val scope = CoroutineScope(Dispatchers.Default + SupervisorJob())

    override fun start(): Result<Unit> {
        requireState<InvestigationState.Idle>().getOrElse { return Result.failure(it) }

        transitionTo(InvestigationState.Investigating(0, totalVideos))

        // Start all site investigators
        for ((_, investigator) in siteInvestigators) {
            investigator.start()
        }

        // Launch monitor coroutines per site
        scope.launch {
            try {
                val monitorJobs = siteInvestigators.map { (_, investigator) ->
                    launch {
                        investigator.state.first { state ->
                            when (state) {
                                is SiteInvestigationState.Investigating -> {
                                    updateAggregatedProgress()
                                    false
                                }
                                is SiteInvestigationState.Completed -> {
                                    updateAggregatedProgress()
                                    true
                                }
                                is SiteInvestigationState.Failed -> {
                                    siteInvestigators.values.forEach { it.close() }
                                    savePlan()
                                    transitionTo(InvestigationState.Failed(state.exception))
                                    true
                                }
                                else -> false
                            }
                        }
                    }
                }

                // Launch periodic save coroutine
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

        return Result.success(Unit)
    }

    override suspend fun cleanup() {
        scope.cancel()
        scope.coroutineContext[Job]?.join()
        savePlan()
        siteInvestigators.values.forEach { it.close() }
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
            // Read the latest state, merge investigation results
            val siteStates = siteInvestigators.mapValues { it.value.state.value }

            val updatedSites = currentPlan.sites.toMutableMap()

            siteStates.forEach { (siteName, siteState) ->
                when (siteState) {
                    is SiteInvestigationState.Investigating,
                    is SiteInvestigationState.Completed,
                    is SiteInvestigationState.Failed -> {
                        val results = when (siteState) {
                            is SiteInvestigationState.Investigating -> siteState.results
                            is SiteInvestigationState.Completed -> siteState.results
                            is SiteInvestigationState.Failed -> siteState.results
                        }

                        results.forEach { (courseName, videos) ->
                            val existingCourseMap = updatedSites[siteName] ?: emptyMap()
                            val existingCourse = existingCourseMap[courseName]

                            if (existingCourse != null) {
                                val updatedVideos = existingCourse.videos.toMutableMap()
                                videos.forEach { (videoName, videoData) ->
                                    val existingVideo = updatedVideos[videoName]
                                    if (existingVideo != null) {
                                        // Merge: Investigation owns duration/watched, Playback owns finished
                                        updatedVideos[videoName] = existingVideo.copy(
                                            duration = videoData.duration,
                                            watched = videoData.watched
                                            // Keep existing 'finished' from Playback
                                        )
                                    }
                                }
                                val updatedCourse = existingCourse.copy(videos = updatedVideos)
                                updatedSites[siteName] = existingCourseMap + (courseName to updatedCourse)
                            }
                        }
                    }
                    SiteInvestigationState.Idle -> {}
                }
            }

            currentPlan.copy(sites = updatedSites)
        }.onFailure { exception ->
            logger.error(exception) { "Failed to save plan: ${exception.message}" }
        }
    }
}
