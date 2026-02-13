package service.investigation

import kotlinx.coroutines.flow.StateFlow

interface InvestigateManager : AutoCloseable {
    val state: StateFlow<InvestigationState>
    fun start(): Result<Unit>
}
