package service.investigation

import domain.Course
import domain.Plan
import domain.Video
import infrastructure.investigator.VideoData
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
    private val initialPlan: Plan,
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
        val updatedPlan = buildUpdatedPlan()
        return planFile.update(updatedPlan)
            .onFailure { exception ->
                logger.error(exception) { "Failed to save plan: ${exception.message}" }
            }
    }

    private fun buildUpdatedPlan(): Plan {
        val updatedSites = initialPlan.sites.toMutableMap()

        for ((siteName, investigator) in siteInvestigators) {
            val siteResults = when (val siteState = investigator.state.value) {
                is SiteInvestigationState.Investigating -> siteState.results
                is SiteInvestigationState.Completed -> siteState.results
                is SiteInvestigationState.Failed -> siteState.results
                else -> emptyMap()
            }

            if (siteResults.isEmpty()) continue

            val existingCourses = updatedSites[siteName]!!
            val updatedCourses = existingCourses.toMutableMap()

            for ((courseName, videoResults) in siteResults) {
                val existingCourse = updatedCourses[courseName]!!
                val updatedVideos = existingCourse.videos.toMutableMap()

                for ((videoName, videoData) in videoResults) {
                    val existingVideo = updatedVideos[videoName]!!
                    updatedVideos[videoName] = existingVideo.copy(
                        finished = videoData.finished,
                        duration = videoData.duration,
                        watched = videoData.watched
                    )
                }

                updatedCourses[courseName] = existingCourse.copy(videos = updatedVideos)
            }

            updatedSites[siteName] = updatedCourses
        }

        return initialPlan.copy(sites = updatedSites)
    }
}
