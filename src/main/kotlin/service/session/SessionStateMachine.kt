package service.session

import kotlinx.coroutines.flow.StateFlow

interface SessionStateMachine : AutoCloseable {
    val state: StateFlow<SessionState>
    fun start(): Result<Unit>
}