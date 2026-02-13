package service.investigation

import kotlinx.coroutines.flow.StateFlow

interface SiteInvestigator : AutoCloseable {
    val state: StateFlow<SiteInvestigationState>
    fun start(): Result<Unit>
}
