package service.execution

import domain.Course
import domain.Plan
import domain.SupportedSite
import infrastructure.investigator.VideoInvestigator
import infrastructure.persistent.PlanFile
import infrastructure.player.VideoPlayer
import infrastructure.session.SessionHost
import kotlinx.coroutines.flow.StateFlow
import service.session.SessionsManager
import util.sessionsCheck.sessionsCheck
import util.state.AbstractManagerFactory

class ExecuteManagerFactoryImpl(
    private val sessionsManager: SessionsManager,
    private val siteExecutorFactory: (SessionHost, VideoPlayer, VideoInvestigator, Map<String, Course>) -> SiteExecutor,
    private val planFileFactory: (String) -> PlanFile
) : AbstractManagerFactory<ExecuteManager, ExecutionState>(), ExecuteManagerFactory {

    override val managerStateFlow: (ExecuteManager) -> StateFlow<ExecutionState> = { it.state }
    override fun notFoundException() = ExecutionException.ManagerNotFoundException()

    override fun create(plan: Plan): Result<ExecuteManager> {
        if (currentManager != null) {
            return Result.failure(ExecutionException.ManagerAlreadyExistsException())
        }

        val readySites = sessionsCheck(sessionsManager, plan.sites.keys.toList())
            .getOrElse { return Result.failure(it) }

        // 过滤未完成的视频
        val siteExecutorFactories = mutableMapOf<SupportedSite, () -> SiteExecutor>()
        var totalVideos = 0

        for ((site, sessionHost) in readySites) {
            val siteCourses = plan.sites[site]!!
            val unfinishedCount = siteCourses.values
                .flatMap { it.videos.values }
                .count { !it.finished }

            if (unfinishedCount > 0) {
                totalVideos += unfinishedCount
                siteExecutorFactories[site] = {
                    siteExecutorFactory(
                        sessionHost,
                        site.videoPlayerFactory(),
                        site.investigatorFactory(),
                        siteCourses
                    )
                }
            }
        }

        if (totalVideos == 0) {
            return Result.failure(ExecutionException.AllVideosFinishedException())
        }

        val manager = ExecuteManagerImpl(
            siteExecutorFactory = { site -> siteExecutorFactories[site]!!() },
            planFile = planFileFactory(plan.name),
            sites = siteExecutorFactories.keys.toList()
        )
        currentManager = manager
        return Result.success(manager)
    }
}
