package service.execution

import domain.Plan
import util.state.Closeable

interface ExecuteManagerFactory : Closeable {
    fun create(plan: Plan): Result<ExecuteManager>
    fun getManager(): Result<ExecuteManager>
    fun getState(): Result<ExecutionState>
}
