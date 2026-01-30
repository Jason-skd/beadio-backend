package service.session

import domain.SupportedSite
import util.logger.CustomException
import util.logger.LogLevel

sealed class SessionManagerException(override val message: String, cause: Throwable? = null) :
    CustomException(message, cause) {

    data class SessionAlreadyExistsException(
        val site: SupportedSite,
        override val message: String = "Session already exists for site: ${site.name}"
    ) : SessionManagerException(message) {
        override val logLevel: LogLevel = LogLevel.WARN
    }

    data class SessionNotFoundException(
        val site: SupportedSite,
        override val message: String = "Session not found for site: ${site.name}"
    ) : SessionManagerException(message) {
        override val logLevel: LogLevel = LogLevel.DEBUG
    }

    data class SessionNotReadyException(
        val site: SupportedSite,
        val currentState: SessionState,
        override val message: String = "Session not ready for site: ${site.name}, current state: $currentState"
    ) : SessionManagerException(message) {
        override val logLevel: LogLevel = LogLevel.DEBUG
    }
}