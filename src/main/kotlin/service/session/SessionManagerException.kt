package service.session

import com.github.jasonskd.api.SessionExceptionType
import domain.SupportedSite
import util.logger.CustomException
import util.logger.LogLevel

sealed class SessionManagerException(override val message: String, cause: Throwable? = null) :
    CustomException(message, cause) {
    abstract val exceptionType: SessionExceptionType

    data class SessionAlreadyExistsException(
        val site: SupportedSite,
        override val message: String = "Session already exists for site: ${site.name}"
    ) : SessionManagerException(message) {
        override val logLevel: LogLevel = LogLevel.WARN
        override val displayName: String = "session已存在: ${site.displayName}"
        override val exceptionType = SessionExceptionType.SESSION_ALREADY_EXISTS
    }

    data class SessionNotFoundException(
        val site: SupportedSite,
        override val message: String = "Session not found for site: ${site.name}"
    ) : SessionManagerException(message) {
        override val logLevel: LogLevel = LogLevel.DEBUG
        override val displayName: String = "session不存在: ${site.displayName}"
        override val exceptionType = SessionExceptionType.SESSION_NOT_FOUND
    }

    data class SessionNotReadyException(
        val site: SupportedSite,
        val currentState: SessionState,
        override val message: String = "Session not ready for site: ${site.name}, current state: $currentState"
    ) : SessionManagerException(message) {
        override val logLevel: LogLevel = LogLevel.DEBUG
        override val displayName: String = "session未就绪: ${site.displayName} (当前状态: $currentState)"
        override val exceptionType = SessionExceptionType.SESSION_NOT_READY
    }
}