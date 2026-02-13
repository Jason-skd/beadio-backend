package service.plan

import domain.SupportedSite

interface PlanCreationManagerFactory : AutoCloseable {
    fun create(sites: List<SupportedSite>): Result<PlanCreationManager>
    fun getManager(): Result<PlanCreationManager>
    fun getState(): Result<PlanCreationState>
    override fun close()
}
