package service.execution

import kotlinx.coroutines.flow.StateFlow
import util.state.Closeable

interface SiteExecutor : Closeable {
    val state: StateFlow<SiteExecutionState>
    fun start(): Result<Unit>
}
