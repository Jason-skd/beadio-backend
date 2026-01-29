package com.github.jason_skd.infrastructure.session

import com.github.jason_skd.util.logger.CustomException
import com.github.jason_skd.util.logger.LogLevel

sealed class SessionException(override val message: String, cause: Throwable? = null) :
    CustomException(message, cause) {
    abstract override val logLevel: LogLevel

    data class AuthenticationFailedException(override val message: String = "Authentication failed") :
        SessionException(message) {
        override val logLevel: LogLevel = LogLevel.INFO
    }

    data class LoginCanceledException(override val message: String = "Login canceled") : SessionException(message) {
        override val logLevel: LogLevel = LogLevel.WARN
    }

    data class LoginTimeoutException(override val message: String = "Login Timeout") : SessionException(message) {
        override val logLevel: LogLevel = LogLevel.WARN
    }

    data class UnknownPlaywrightException(
        override val message: String = "Unknown Exception",
        override val cause: Throwable
    ) : SessionException(message, cause) {
        override val logLevel: LogLevel = LogLevel.ERROR
    }

    data class TokenNotFoundException(override val message: String = "Token not found") : SessionException(message) {
        override val logLevel: LogLevel = LogLevel.DEBUG
    }

    data class TokenReadException(
        override val message: String = "Failed to read token",
        override val cause: Throwable
    ) : SessionException(message, cause) {
        override val logLevel: LogLevel = LogLevel.WARN
    }
}