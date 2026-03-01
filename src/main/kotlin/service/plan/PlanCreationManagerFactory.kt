package service.plan

import domain.SupportedSite
import util.state.Closeable

interface PlanCreationManagerFactory : Closeable {
    fun create(sites: List<SupportedSite>): Result<PlanCreationManager>
    fun getManager(): Result<PlanCreationManager>
    fun getState(): Result<PlanCreationState>
}
