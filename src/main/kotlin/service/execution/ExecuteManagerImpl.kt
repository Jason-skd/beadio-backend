package service.execution

import infrastructure.persistent.PlanFile
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import mu.KLogger
import mu.KotlinLogging
import util.state.AbstractStateMachine

/**
 * ExecuteManager 实现
 * 协调多个 SiteExecutor，聚合状态，定期保存，失败时重试
 *
 * 通过 ExecuteManagerFactory.create() 创建
 */
class ExecuteManagerImpl(
    private val siteExecutorFactory: (String) -> SiteExecutor,
    private val planFile: PlanFile,
    private val siteNames: List<String>
) : ExecuteManager, AbstractStateMachine<ExecutionState>(ExecutionState.Idle) {

    companion object {
        const val SAVE_INTERVAL_MS = 30_000L
        const val MAX_RETRIES = 3
    }

    override val logger: KLogger = KotlinLogging.logger {}

    private val scope = CoroutineScope(Dispatchers.Default + SupervisorJob())
    private val siteExecutors = mutableMapOf<String, SiteExecutor>()
    private val retryCount = mutableMapOf<String, Int>()

    override fun start(): Result<Unit> {
        requireState<ExecutionState.Idle>().getOrElse { return Result.failure(it) }

        // Initialize executors
        for (siteName in siteNames) {
            siteExecutors[siteName] = siteExecutorFactory(siteName)
            retryCount[siteName] = 0
        }

        transitionTo(ExecutionState.Executing(getSiteStates()))

        // Start all site executors
        for ((_, executor) in siteExecutors) {
            executor.start()
        }

        // Launch monitor coroutines per site
        scope.launch {
            try {
                val monitorJobs = siteExecutors.map { (siteName, executor) ->
                    launch { siteMonitorJob(siteName, executor) }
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

                if (this@ExecuteManagerImpl.state.value !is ExecutionState.Failed) {
                    savePlan()
                    transitionTo(ExecutionState.Completed)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                transitionTo(ExecutionState.Failed(e))
            }
        }

        return Result.success(Unit)
    }

    override suspend fun cleanup() {
        scope.cancel()
        scope.coroutineContext[Job]?.join()
        savePlan()
        siteExecutors.values.forEach { it.close() }
    }

    private fun updateAggregatedState() {
        transitionTo(ExecutionState.Executing(getSiteStates()))
    }

    private fun getSiteStates(): Map<String, SiteExecutionState> {
        return siteExecutors.mapValues { it.value.state.value }
    }

    private fun handleSiteFailure(siteName: String, executor: SiteExecutor, failedState: SiteExecutionState.Failed) {
        val currentRetries = retryCount[siteName] ?: 0

        if (currentRetries < MAX_RETRIES) {
            logger.warn { "Site $siteName failed, retrying ($currentRetries/$MAX_RETRIES)" }
            retryCount[siteName] = currentRetries + 1

            // Close failed executor
            executor.close()

            // Create new executor and restart
            val newExecutor = siteExecutorFactory(siteName)
            siteExecutors[siteName] = newExecutor
            newExecutor.start()

            // Re-launch monitor for this site
            scope.launch {
                siteMonitorJob(siteName, newExecutor)
            }
        } else {
            logger.error { "Site $siteName failed after $MAX_RETRIES retries" }
            siteExecutors.values.forEach { it.close() }
            savePlan()
            transitionTo(
                ExecutionState.Failed(
                    ExecutionException.SiteExecutionFailedException(siteName, failedState.exception)
                )
            )
        }
    }

    private suspend fun siteMonitorJob(siteName: String, executor: SiteExecutor) = run {
        executor.state.first { state ->
            when (state) {
                is SiteExecutionState.Executing -> {
                    updateAggregatedState()
                    false
                }

                is SiteExecutionState.Completed -> {
                    updateAggregatedState()
                    true
                }

                is SiteExecutionState.Failed -> {
                    handleSiteFailure(siteName, executor, state)
                    true
                }

                else -> false
            }
        }
    }

    private fun savePlan(): Result<Unit> {
        return planFile.update { currentPlan ->
            val siteStates = siteExecutors.mapValues { it.value.state.value }
            val updatedSites = currentPlan.sites.toMutableMap()

            siteStates.forEach { (siteName, siteState) ->
                when (siteState) {
                    is SiteExecutionState.Executing,
                    is SiteExecutionState.Completed -> {
                        val existingCourseMap = updatedSites[siteName] ?: emptyMap()

                        updatedSites[siteName] = existingCourseMap.mapValues { (_, course) ->
                            val updatedVideos = course.videos.mapValues { (_, video) ->
                                // Mark as finished if completed
                                if (siteState is SiteExecutionState.Completed) {
                                    video.copy(finished = true)
                                } else {
                                    video
                                }
                            }
                            course.copy(videos = updatedVideos)
                        }
                    }

                    else -> {}
                }
            }

            currentPlan.copy(sites = updatedSites)
        }.onFailure { exception ->
            logger.error(exception) { "Failed to save plan: ${exception.message}" }
        }
    }
}
