package api

import infrastructure.session.SessionCreatingException
import io.ktor.http.*
import kotlinx.serialization.Serializable
import service.session.SessionManagerException

@Serializable
data class SessionExceptionResponse(
    override val message: String,
    override val exceptionType: SessionExceptionType
) : ExceptionResponse<Unit> {
    override val data: Unit? get() = null

    companion object {
        fun resolve(ex: Throwable): Pair<HttpStatusCode, SessionExceptionResponse>? = when (ex) {
            is SessionManagerException -> statusFor(ex) to from(ex)
            is SessionCreatingException -> HttpStatusCode.InternalServerError to SessionExceptionResponse(
                message = ex.displayName,
                exceptionType = SessionExceptionType.SESSION_CREATION_FAILED
            )
            else -> null
        }

        private fun statusFor(ex: SessionManagerException): HttpStatusCode = when (ex) {
            is SessionManagerException.SessionAlreadyExistsException -> HttpStatusCode.Conflict
            is SessionManagerException.SessionNotFoundException -> HttpStatusCode.NotFound
            is SessionManagerException.SessionNotReadyException -> HttpStatusCode.Conflict
        }

        private fun from(ex: SessionManagerException) = SessionExceptionResponse(
            message = ex.displayName,
            exceptionType = when (ex) {
                is SessionManagerException.SessionAlreadyExistsException -> SessionExceptionType.SESSION_ALREADY_EXISTS
                is SessionManagerException.SessionNotFoundException -> SessionExceptionType.SESSION_NOT_FOUND
                is SessionManagerException.SessionNotReadyException -> SessionExceptionType.SESSION_NOT_READY
            }
        )
    }
}
