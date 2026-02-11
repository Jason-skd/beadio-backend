package service.execution

import domain.Plan

interface ExecuteManagerFactory : AutoCloseable {
    fun create(plan: Plan): Result<ExecuteManager>
    fun getManager(): ExecuteManager?
    fun getState(): Result<ExecutionState>
}
