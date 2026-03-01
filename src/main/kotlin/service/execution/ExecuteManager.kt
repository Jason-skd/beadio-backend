package service.execution

import kotlinx.coroutines.flow.StateFlow
import util.state.Closeable

interface ExecuteManager : Closeable {
    val state: StateFlow<ExecutionState>
    fun start(): Result<Unit>
}
