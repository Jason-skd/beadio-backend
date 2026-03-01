package service.investigation

import kotlinx.coroutines.flow.StateFlow
import util.state.Closeable

interface InvestigateManager : Closeable {
    val state: StateFlow<InvestigationState>
    fun start(): Result<Unit>
}
