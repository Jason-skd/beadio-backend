package service.investigation

import domain.Plan
import util.state.Closeable

interface InvestigateManagerFactory : Closeable {
    fun create(plan: Plan): Result<InvestigateManager>
    fun getManager(): Result<InvestigateManager>
    fun getState(): Result<InvestigationState>
}
