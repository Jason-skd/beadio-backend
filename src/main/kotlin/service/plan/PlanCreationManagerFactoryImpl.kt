package service.plan

import domain.SupportedSite
import infrastructure.persistent.PlanFile
import infrastructure.session.SessionHost
import service.session.SessionsManager

class PlanCreationManagerFactoryImpl(
    private val sessionsManager: SessionsManager,
    private val sitePlanCreatorFactory: (String, SessionHost) -> SitePlanCreator,
    private val planFileFactory: (String) -> PlanFile
) : PlanCreationManagerFactory {

    private var currentManager: PlanCreationManager? = null

    override fun create(sites: List<SupportedSite>): Result<PlanCreationManager> {
        if (currentManager != null) {
            return Result.failure(PlanCreationException.ManagerAlreadyExistsException())
        }

        val notReadySites = mutableListOf<SupportedSite>()
        val readySites = mutableMapOf<SupportedSite, SessionHost>()

        for (site in sites) {
            val sessionHost = sessionsManager.getSessionHost(site).getOrElse {
                notReadySites.add(site)
                continue
            }

            readySites[site] = sessionHost
        }

        if (notReadySites.isNotEmpty()) {
            return Result.failure(PlanCreationException.SessionsNotReadyException(notReadySites))
        }

        // 全部就绪，创建 Manager 并初始化 Creators
        val creators = readySites.map { (site, sessionHost) ->
            site.name to sitePlanCreatorFactory(site.name, sessionHost)
        }.toMap()

        val manager = PlanCreationManagerImpl(
            creators = creators,
            planFileFactory = planFileFactory
        )
        currentManager = manager
        return Result.success(manager)
    }

    override fun getManager(): PlanCreationManager? = currentManager

    override fun getState(): Result<PlanCreationState> {
        val manager = currentManager
            ?: return Result.failure(PlanCreationException.ManagerNotFoundException())
        return Result.success(manager.state.value)
    }

    override fun close() {
        currentManager?.close()
        currentManager = null
    }
}
