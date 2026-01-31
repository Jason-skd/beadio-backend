package com.github.jasonskd.api

import kotlinx.serialization.Serializable
import service.session.SessionManagerException

@Serializable
data class SessionExceptionResponse(
    override val message: String,
    override val exceptionType: ExceptionType
) : ExceptionResponse<Unit> {
    override val data: Unit?
        get() = null

    companion object {
        fun from(ex: SessionManagerException): SessionExceptionResponse {
            return SessionExceptionResponse(
                message = ex.displayName,
                exceptionType = when (ex) {
                    is SessionManagerException.SessionAlreadyExistsException -> SessionExceptionType.SESSION_ALREADY_EXISTS
                    is SessionManagerException.SessionNotFoundException -> SessionExceptionType.SESSION_NOT_FOUND
                    is SessionManagerException.SessionNotReadyException -> SessionExceptionType.SESSION_NOT_READY
                }
            )
        }
    }
}