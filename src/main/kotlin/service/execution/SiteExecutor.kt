package service.execution

import kotlinx.coroutines.flow.StateFlow

interface SiteExecutor : AutoCloseable {
    val state: StateFlow<SiteExecutionState>
    fun start(): Result<Unit>
}
