package service.plan

import domain.Course
import domain.Plan
import infrastructure.fetcher.FetchedCourse
import infrastructure.persistent.PlanFile
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import mu.KLogger
import mu.KotlinLogging
import util.state.AbstractStateMachine

/**
 * PlanCreationManager 实现
 * 协调多个 SitePlanCreator 实例，管理整体计划创建流程
 *
 * 通过 PlanCreationManagerFactory.create() 创建
 */
class PlanCreationManagerImpl(
    private val creators: Map<String, SitePlanCreator>,
    private val planFileFactory: (String) -> PlanFile
) : PlanCreationManager, AbstractStateMachine<PlanCreationState>(
    PlanCreationState.Idle(creators.keys.toList())
) {

    override val logger: KLogger = KotlinLogging.logger {}

    private val scope = CoroutineScope(Dispatchers.Default + SupervisorJob())

    override fun fetchAllCourses(): Result<Unit> {
        requireState<PlanCreationState.Idle>().getOrElse { return Result.failure(it) }

        transitionTo(PlanCreationState.FetchingCourses(emptyList(), creators.size))

        scope.launch {
            try {
                val results = mutableMapOf<String, List<FetchedCourse>>()
                val completedSites = mutableListOf<String>()

                // 启动所有网站的课程收集
                creators.forEach { (_, creator) ->
                    creator.fetchCourses()
                }

                // 等待所有网站完成
                for ((siteName, creator) in creators) {
                    val terminalState = creator.state.first { state ->
                        state is SitePlanCreationState.CoursesReady || state is SitePlanCreationState.Failed
                    }

                    when (terminalState) {
                        is SitePlanCreationState.CoursesReady -> {
                            results[siteName] = terminalState.courses
                            completedSites.add(siteName)
                            transitionTo(PlanCreationState.FetchingCourses(completedSites.toList(), creators.size))
                        }

                        is SitePlanCreationState.Failed -> {
                            cancelOtherCreators(siteName)
                            transitionTo(
                                PlanCreationState.Failed(
                                    exception = PlanCreationException.SiteFetchFailedException(
                                        siteName,
                                        terminalState.exception
                                    )
                                )
                            )
                            return@launch
                        }

                        else -> {}
                    }
                }

                transitionTo(PlanCreationState.AwaitingCourseSelection(results))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                transitionTo(PlanCreationState.Failed(e))
            }
        }

        return Result.success(Unit)
    }

    override fun fetchVideos(selection: Map<String, List<Int>>): Result<Unit> {
        val currentState = requireState<PlanCreationState.AwaitingCourseSelection>()
            .getOrElse { return Result.failure(it) }

        // 验证索引
        for ((siteName, indices) in selection) {
            // api层务必保证传入的 siteName 是有效的
            val courses = currentState.courses[siteName]!!
            for (index in indices) {
                if (index !in courses.indices) {
                    return Result.failure(
                        PlanCreationException.IndexOutOfBoundsException(
                            siteName = siteName,
                            index = index,
                            size = courses.size
                        )
                    )
                }
            }
        }

        val initialProgress = selection.mapValues { (_, indices) -> 0 to indices.size }
        transitionTo(PlanCreationState.FetchingVideos(initialProgress))

        scope.launch {
            try {
                // 启动所有网站的视频收集
                for ((siteName, indices) in selection) {
                    creators[siteName]?.fetchVideos(indices)
                }

                // 等待所有网站完成
                for ((siteName, _) in selection) {
                    val creator = creators[siteName]!!

                    val terminalState = creator.state.first { state ->
                        state is SitePlanCreationState.VideosReady || state is SitePlanCreationState.Failed
                    }

                    when (terminalState) {
                        is SitePlanCreationState.Failed -> {
                            cancelOtherCreators(siteName)
                            transitionTo(
                                PlanCreationState.Failed(
                                    PlanCreationException.SiteFetchFailedException(
                                        siteName,
                                        terminalState.exception
                                    )
                                )
                            )
                            return@launch
                        }

                        else -> {}
                    }
                }

                transitionTo(PlanCreationState.AwaitingPlanSave)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                transitionTo(PlanCreationState.Failed(e))
            }
        }

        return Result.success(Unit)
    }

    override fun savePlan(planName: String): Result<Unit> {
        requireState<PlanCreationState.AwaitingPlanSave>().getOrElse { return Result.failure(it) }

        // 收集所有 Creator 的视频数据
        val sites = mutableMapOf<String, Map<String, Course>>()
        for ((siteName, creator) in creators) {
            val creatorState = creator.state.value
            if (creatorState is SitePlanCreationState.VideosReady) {
                sites[siteName] = creatorState.courses.associateBy { it.name }
            }
        }

        val plan = Plan(name = planName, sites = sites)
        val planFile = planFileFactory(planName)

        return planFile.update(plan).fold(
            onSuccess = {
                transitionTo(PlanCreationState.Completed(planName))
                Result.success(Unit)
            },
            onFailure = { exception ->
                val exception = PlanCreationException.PlanSaveFailedException(planName, exception)
                transitionTo(PlanCreationState.Failed(exception))
                Result.failure(exception)
            }
        )
    }

    override suspend fun cleanup() {
        scope.cancel()

        scope.coroutineContext[Job]?.join()
        closeCreators()
    }

    private fun closeCreators() {
        creators.values.forEach { it.close() }
    }

    private fun cancelOtherCreators(exceptSiteName: String) {
        creators.filter { it.key != exceptSiteName }.values.forEach { it.close() }
    }
}
