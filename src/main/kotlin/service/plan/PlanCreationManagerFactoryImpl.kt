package service.plan

import domain.SupportedSite
import infrastructure.persistent.PlanFile
import infrastructure.session.SessionHost
import kotlinx.coroutines.flow.StateFlow
import service.session.SessionsManager
import util.sessionsCheck.sessionsCheck
import util.state.AbstractManagerFactory

class PlanCreationManagerFactoryImpl(
    private val sessionsManager: SessionsManager,
    private val sitePlanCreatorFactory: (SupportedSite, SessionHost) -> SitePlanCreator,
    private val planFileFactory: (String) -> PlanFile
) : AbstractManagerFactory<PlanCreationManager, PlanCreationState>(), PlanCreationManagerFactory {

    override val managerStateFlow: (PlanCreationManager) -> StateFlow<PlanCreationState> = { it.state }
    override fun notFoundException() = PlanCreationException.ManagerNotFoundException()

    override fun create(sites: List<SupportedSite>): Result<PlanCreationManager> {
        if (currentManager != null) {
            return Result.failure(PlanCreationException.ManagerAlreadyExistsException())
        }

        val readySites = sessionsCheck(sessionsManager, sites)
            .getOrElse { return Result.failure(it) }

        val creators = readySites.map { (site, sessionHost) ->
            site to sitePlanCreatorFactory(site, sessionHost)
        }.toMap()

        val manager = PlanCreationManagerImpl(
            creators = creators,
            planFileFactory = planFileFactory
        )
        currentManager = manager
        return Result.success(manager)
    }
}
