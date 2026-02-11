package service.execution

import kotlinx.coroutines.flow.StateFlow

interface ExecuteManager : AutoCloseable {
    val state: StateFlow<ExecutionState>
    fun start(): Result<Unit>
}
