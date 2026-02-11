package service.execution

import domain.Course
import domain.Plan
import infrastructure.investigator.VideoInvestigator
import infrastructure.persistent.PlanFile
import infrastructure.player.VideoPlayer
import infrastructure.session.SessionHost
import service.session.SessionsManager
import util.sessionsCheck.sessionsCheck

class ExecuteManagerFactoryImpl(
    private val sessionsManager: SessionsManager,
    private val siteExecutorFactory: (SessionHost, VideoPlayer, VideoInvestigator, Map<String, Course>) -> SiteExecutor,
    private val planFileFactory: (String) -> PlanFile
) : ExecuteManagerFactory {

    private var currentManager: ExecuteManager? = null

    override fun create(plan: Plan): Result<ExecuteManager> {
        if (currentManager != null) {
            return Result.failure(ExecutionException.ManagerAlreadyExistsException())
        }

        // Validate sessions and collect ready sites
        val readySites = sessionsCheck(sessionsManager, plan.sites.keys.toList())
            .getOrElse { return Result.failure(it) }

        // Filter unfinished videos per site
        val siteExecutorFactories = mutableMapOf<String, () -> SiteExecutor>()
        var totalVideos = 0

        for ((site, sessionHost) in readySites) {
            val siteCourses = plan.sites[site.name]!!
            val unfinishedCount = siteCourses.values
                .flatMap { it.videos.values }
                .count { !it.finished }

            if (unfinishedCount > 0) {
                totalVideos += unfinishedCount
                siteExecutorFactories[site.name] = {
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
            siteExecutorFactory = { siteName -> siteExecutorFactories[siteName]!!() },
            planFile = planFileFactory(plan.name),
            siteNames = siteExecutorFactories.keys.toList()
        )
        currentManager = manager
        return Result.success(manager)
    }

    override fun getManager(): ExecuteManager? = currentManager

    override fun getState(): Result<ExecutionState> {
        val manager = currentManager
            ?: return Result.failure(ExecutionException.ManagerNotFoundException())
        return Result.success(manager.state.value)
    }

    override fun close() {
        currentManager?.close()
        currentManager = null
    }
}
