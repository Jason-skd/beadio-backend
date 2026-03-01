package api

import kotlinx.serialization.Serializable

@Serializable
enum class SessionExceptionType : ExceptionType {
    SESSION_ALREADY_EXISTS,
    SESSION_NOT_FOUND,
    SESSION_NOT_READY,
    SESSION_CREATION_FAILED
}
