package service.investigation

import domain.Course
import domain.Plan
import domain.SupportedSite
import infrastructure.investigator.VideoInvestigator
import infrastructure.persistent.PlanFile
import infrastructure.session.SessionHost
import service.session.SessionsManager
import util.sessionsCheck.sessionsCheck

class InvestigateManagerFactoryImpl(
    private val sessionsManager: SessionsManager,
    private val siteInvestigatorFactory: (SessionHost, VideoInvestigator, Map<String, Course>) -> SiteInvestigator,
    private val planFileFactory: (String) -> PlanFile
) : InvestigateManagerFactory {

    private var currentManager: InvestigateManager? = null

    override fun create(plan: Plan): Result<InvestigateManager> {
        if (currentManager != null) {
            return Result.failure(InvestigationException.ManagerAlreadyExistsException())
        }

        // Validate sessions and collect ready sites
        val readySites = sessionsCheck(sessionsManager, plan.sites.keys.toList())
            .getOrElse { return Result.failure(it) }

        // Filter uncollected videos per site
        val siteInvestigators = mutableMapOf<String, SiteInvestigator>()
        var totalVideos = 0

        for ((site, sessionHost) in readySites) {
            val siteCourses = plan.sites[site.name]!!
            val filteredCourses = mutableMapOf<String, Course>()

            for ((courseName, course) in siteCourses) {
                val uncollectedVideos = course.videos.filter { (_, video) ->
                    !isFullyCollected(video)
                }
                if (uncollectedVideos.isNotEmpty()) {
                    filteredCourses[courseName] = course.copy(videos = uncollectedVideos)
                    totalVideos += uncollectedVideos.size
                }
            }

            if (filteredCourses.isNotEmpty()) {
                val investigator = siteInvestigatorFactory(
                    sessionHost,
                    site.investigatorFactory(),
                    filteredCourses
                )
                siteInvestigators[site.name] = investigator
            }
        }

        if (totalVideos == 0) {
            return Result.failure(InvestigationException.AllVideosCollectedException())
        }

        val manager = InvestigateManagerImpl(
            initialPlan = plan,
            siteInvestigators = siteInvestigators,
            planFile = planFileFactory(plan.name),
            totalVideos = totalVideos
        )
        currentManager = manager
        return Result.success(manager)
    }

    override fun getManager(): InvestigateManager? = currentManager

    override fun getState(): Result<InvestigationState> {
        val manager = currentManager
            ?: return Result.failure(InvestigationException.ManagerNotFoundException())
        return Result.success(manager.state.value)
    }

    override fun close() {
        currentManager?.close()
        currentManager = null
    }

    private fun isFullyCollected(video: domain.Video): Boolean {
        return video.duration != null && video.watched != null && video.finished
    }
}
