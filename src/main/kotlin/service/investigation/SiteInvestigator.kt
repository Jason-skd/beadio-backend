package service.investigation

import kotlinx.coroutines.flow.StateFlow
import util.state.Closeable

interface SiteInvestigator : Closeable {
    val state: StateFlow<SiteInvestigationState>
    fun start(): Result<Unit>
}
