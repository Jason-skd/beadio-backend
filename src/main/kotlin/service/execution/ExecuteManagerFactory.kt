package service.execution

import domain.Plan

interface ExecuteManagerFactory : AutoCloseable {
    fun create(plan: Plan): Result<ExecuteManager>
    fun getManager(): Result<ExecuteManager>
    fun getState(): Result<ExecutionState>
}
