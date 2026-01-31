package infrastructure.session

import util.logger.CustomException
import util.logger.LogLevel

sealed class SessionException(override val message: String, cause: Throwable? = null) :
    CustomException(message, cause) {

    data class AuthenticationFailedException(override val message: String = "Authentication failed") :
        SessionException(message) {
        override val logLevel: LogLevel = LogLevel.INFO
        override val displayName: String
            get() = "登录校验失败❌"
    }

    data class LoginCanceledException(override val message: String = "Login canceled") :
        SessionException(message) {
        override val logLevel: LogLevel = LogLevel.WARN
        override val displayName: String
            get() = "登录被取消🚫"
    }

    data class LoginTimeoutException(override val message: String = "Login timeout") :
        SessionException(message) {
        override val logLevel: LogLevel = LogLevel.WARN
        override val displayName: String
            get() = "登录超时⏰"
    }

    data class TokenNotFoundException(override val message: String = "Token not found") :
        SessionException(message) {
        override val logLevel: LogLevel = LogLevel.DEBUG
        override val displayName: String
            get() = "未找到登录令牌🔑"
    }

    data class TokenReadException(
        override val message: String = "Failed to read token",
        override val cause: Throwable
    ) : SessionException(message, cause) {
        override val logLevel: LogLevel = LogLevel.WARN
        override val displayName: String
            get() = "读取本地登录令牌时发生错误📝"
    }
}