package service.plan

import domain.Course
import domain.Plan
import domain.SupportedSite
import infrastructure.fetcher.FetchedCourse
import infrastructure.persistent.PlanFile
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import mu.KLogger
import mu.KotlinLogging
import util.state.LoggingStateMachine

class PlanCreationManagerImpl(
    private val creators: Map<SupportedSite, SitePlanCreator>,
    private val planFileFactory: (String) -> PlanFile
) : PlanCreationManager, LoggingStateMachine<PlanCreationState>(
    PlanCreationState.Idle(creators.keys.toList())
) {

    override val logger: KLogger = KotlinLogging.logger {}

    override fun fetchAllCourses(): Result<Unit> {
        requireState<PlanCreationState.Idle>().getOrElse { return Result.failure(it) }

        transitionTo(PlanCreationState.FetchingCourses(emptyList(), creators.size))

        scope.launch {
            try {
                val results = mutableMapOf<SupportedSite, List<FetchedCourse>>()
                val completedSites = mutableListOf<SupportedSite>()

                // 启动所有网站的课程收集
                creators.forEach { (_, creator) ->
                    creator.fetchCourses()
                }

                // 等待所有网站完成
                for ((site, creator) in creators) {
                    val terminalState = creator.state.first { state ->
                        state is SitePlanCreationState.CoursesReady || state is SitePlanCreationState.Failed
                    }

                    if (terminalState is SitePlanCreationState.Failed) {
                        for (creator in creators.values) {
                            creator.close()
                        }
                        transitionTo(PlanCreationState.Failed(terminalState.exception))
                        return@launch
                    }

                    terminalState as SitePlanCreationState.CoursesReady
                    results[site] = terminalState.courses
                    completedSites.add(site)
                    transitionTo(PlanCreationState.FetchingCourses(completedSites.toList(), creators.size))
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

    override fun fetchVideos(selection: Map<SupportedSite, List<Int>>): Result<Unit> {
        requireState<PlanCreationState.AwaitingCourseSelection>()
            .getOrElse { return Result.failure(it) }

        val initialProgress = selection.mapValues { (_, indices) -> 0 to indices.size }
        transitionTo(PlanCreationState.FetchingVideos(initialProgress))

        scope.launch {
            try {
                // 启动所有网站的视频收集
                for ((site, indices) in selection) {
                    val creator = creators[site]!!
                    val result = creator.fetchVideos(indices)
                    if (result.isFailure) {
                        for (creator in creators.values) {
                            creator.close()
                        }
                        transitionTo(PlanCreationState.Failed(result.exceptionOrNull()!!))
                        return@launch
                    }
                }

                // 等待所有网站完成
                for ((site, _) in selection) {
                    val creator = creators[site]!!

                    val terminalState = creator.state.first { state ->
                        state is SitePlanCreationState.VideosReady || state is SitePlanCreationState.Failed
                    }

                    if (terminalState is SitePlanCreationState.Failed) {
                        for (creator in creators.values) {
                            creator.close()
                        }
                        transitionTo(PlanCreationState.Failed(terminalState.exception))
                        return@launch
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
        val sites = mutableMapOf<SupportedSite, Map<String, Course>>()
        for ((site, creator) in creators) {
            val creatorState = creator.state.value
            if (creatorState is SitePlanCreationState.VideosReady) {
                sites[site] = creatorState.courses.associateBy { it.name }
            }
        }

        val plan = Plan(name = planName, sites = sites)
        val planFile = planFileFactory(planName)

        return planFile.create(plan).fold(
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

    override suspend fun onCleanup() {
        for (creator in creators.values) {
            creator.close()
        }
    }
}
