package service.session

import kotlinx.coroutines.flow.StateFlow
import util.state.Closeable

interface SessionStateMachine : Closeable {
    val state: StateFlow<SessionState>
    fun start(): Result<Unit>
}