package service.execution

import domain.SupportedSite
import infrastructure.persistent.PlanFile
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import mu.KLogger
import mu.KotlinLogging
import util.state.LoggingStateMachine

class ExecuteManagerImpl(
    private val siteExecutorFactory: (SupportedSite) -> SiteExecutor,
    private val planFile: PlanFile,
    private val sites: List<SupportedSite>
) : ExecuteManager, LoggingStateMachine<ExecutionState>(ExecutionState.Idle) {

    companion object {
        const val SAVE_INTERVAL_MS = 30_000L
        const val MAX_RETRIES = 3
    }

    override val logger: KLogger = KotlinLogging.logger {}

    private val siteExecutors = mutableMapOf<SupportedSite, SiteExecutor>()
    private val retryCount = mutableMapOf<SupportedSite, Int>()

    override fun start(): Result<Unit> {
        requireState<ExecutionState.Idle>().getOrElse { return Result.failure(it) }

        // 初始化 executor
        for (site in sites) {
            siteExecutors[site] = siteExecutorFactory(site)
            retryCount[site] = 0
        }

        transitionTo(ExecutionState.Executing(getSiteStates()))

        // 启动所有 site executor
        for ((_, executor) in siteExecutors) {
            executor.start()
        }

        // 启动监控协程
        scope.launch {
            try {
                val monitorJobs = siteExecutors.map { (site, executor) ->
                    launch { siteMonitorJob(site, executor) }
                }

                // 启动定期保存协程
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

    override suspend fun onCleanup() {
        savePlan()
        for (executor in siteExecutors.values) {
            executor.close()
        }
    }

    private fun updateAggregatedState() {
        transitionTo(ExecutionState.Executing(getSiteStates()))
    }

    private fun getSiteStates(): Map<SupportedSite, SiteExecutionState> {
        return siteExecutors.mapValues { it.value.state.value }
    }

    private suspend fun handleSiteFailure(site: SupportedSite, executor: SiteExecutor, failedState: SiteExecutionState.Failed) {
        val currentRetries = retryCount[site] ?: 0

        if (currentRetries < MAX_RETRIES) {
            logger.warn { "Site ${site.name} failed, retrying ($currentRetries/$MAX_RETRIES)" }
            retryCount[site] = currentRetries + 1

            // 关闭失败的 executor
            executor.close()

            // 创建新的 executor 并重启
            val newExecutor = siteExecutorFactory(site)
            siteExecutors[site] = newExecutor
            newExecutor.start()

            // 重新启动该站点的监控
            scope.launch {
                siteMonitorJob(site, newExecutor)
            }
        } else {
            for (executor in siteExecutors.values) {
                executor.close()
            }
            savePlan()
            transitionTo(ExecutionState.Failed(failedState.exception))
        }
    }

    private suspend fun siteMonitorJob(site: SupportedSite, executor: SiteExecutor) = run {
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
                    handleSiteFailure(site, executor, state)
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

            siteStates.forEach { (site, siteState) ->
                when (siteState) {
                    is SiteExecutionState.Executing,
                    is SiteExecutionState.Completed -> {
                        val existingCourseMap = updatedSites[site] ?: emptyMap()

                        updatedSites[site] = existingCourseMap.mapValues { (_, course) ->
                            val updatedVideos = course.videos.mapValues { (_, video) ->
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
