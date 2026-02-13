package service.investigation

import domain.Plan

interface InvestigateManagerFactory : AutoCloseable {
    fun create(plan: Plan): Result<InvestigateManager>
    fun getManager(): Result<InvestigateManager>
    fun getState(): Result<InvestigationState>
    override fun close()
}
