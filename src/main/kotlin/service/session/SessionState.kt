package service.session

import infrastructure.session.SessionHost

sealed class SessionState {
    data object Idle : SessionState()
    data object CheckingToken : SessionState()
    data object ValidatingSession : SessionState()
    data object Authenticating : SessionState()
    data class Ready(val sessionHost: SessionHost) : SessionState()
    data class Failed(val error: Throwable? = null) : SessionState()
}