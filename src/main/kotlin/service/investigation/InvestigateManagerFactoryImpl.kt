package service.investigation

import domain.Course
import domain.Plan
import domain.SupportedSite
import infrastructure.investigator.VideoInvestigator
import infrastructure.persistent.PlanFile
import infrastructure.session.SessionHost
import kotlinx.coroutines.flow.StateFlow
import service.session.SessionsManager
import util.sessionsCheck.sessionsCheck
import util.state.AbstractManagerFactory

class InvestigateManagerFactoryImpl(
    private val sessionsManager: SessionsManager,
    private val siteInvestigatorFactory: (SessionHost, VideoInvestigator, Map<String, Course>) -> SiteInvestigator,
    private val planFileFactory: (String) -> PlanFile
) : AbstractManagerFactory<InvestigateManager, InvestigationState>(), InvestigateManagerFactory {

    override val managerStateFlow: (InvestigateManager) -> StateFlow<InvestigationState> = { it.state }
    override fun notFoundException() = InvestigationException.ManagerNotFoundException()

    override fun create(plan: Plan): Result<InvestigateManager> {
        if (currentManager != null) {
            return Result.failure(InvestigationException.ManagerAlreadyExistsException())
        }

        val readySites = sessionsCheck(sessionsManager, plan.sites.keys.toList())
            .getOrElse { return Result.failure(it) }

        // 过滤未收集的视频
        val siteInvestigators = mutableMapOf<SupportedSite, SiteInvestigator>()
        var totalVideos = 0

        for ((site, sessionHost) in readySites) {
            val siteCourses = plan.sites[site]!!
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
                siteInvestigators[site] = investigator
            }
        }

        if (totalVideos == 0) {
            return Result.failure(InvestigationException.AllVideosCollectedException())
        }

        val manager = InvestigateManagerImpl(
            siteInvestigators = siteInvestigators,
            planFile = planFileFactory(plan.name),
            totalVideos = totalVideos
        )
        currentManager = manager
        return Result.success(manager)
    }

    private fun isFullyCollected(video: domain.Video): Boolean {
        return video.duration != null && video.watched != null
    }
}
