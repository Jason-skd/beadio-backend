package infrastructure.session

import util.logger.CustomException
import util.logger.LogLevel

sealed class SessionException(override val message: String, cause: Throwable? = null) :
    CustomException(message, cause) {

    data class AuthenticationFailedException(override val message: String = "Authentication failed") :
        SessionException(message) {
        override val logLevel: LogLevel = LogLevel.INFO
    }

    data class LoginCanceledException(override val message: String = "Login canceled") :
        SessionException(message) {
        override val logLevel: LogLevel = LogLevel.WARN
    }

    data class LoginTimeoutException(override val message: String = "Login timeout") :
        SessionException(message) {
        override val logLevel: LogLevel = LogLevel.WARN
    }

    data class UnknownPlaywrightException(
        override val message: String = "Unknown exception",
        override val cause: Throwable
    ) : SessionException(message, cause) {
        override val logLevel: LogLevel = LogLevel.ERROR
    }

    data class TokenNotFoundException(override val message: String = "Token not found") :
        SessionException(message) {
        override val logLevel: LogLevel = LogLevel.DEBUG
    }

    data class TokenReadException(
        override val message: String = "Failed to read token",
        override val cause: Throwable
    ) : SessionException(message, cause) {
        override val logLevel: LogLevel = LogLevel.WARN
    }
}