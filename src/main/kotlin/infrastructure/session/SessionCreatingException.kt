package infrastructure.session

import util.logger.CustomException
import util.logger.LogLevel

sealed class SessionCreatingException(override val message: String, cause: Throwable? = null) :
    CustomException(message, cause) {

    /**
     * 状态不匹配异常
     * 当 start() 在非 Idle 状态下被调用时返回
     */
    class InvalidStateException(
        val expectedState: String,
        val actualState: String
    ) : SessionCreatingException(
        message = "Invalid state: expected $expectedState, but was $actualState"
    ) {
        override val logLevel = LogLevel.DEBUG
        override val displayName = "状态不匹配: 期望 $expectedState, 实际 $actualState"
    }

    data class AuthenticationFailedException(override val message: String = "Authentication failed") :
        SessionCreatingException(message) {
        override val logLevel: LogLevel = LogLevel.INFO
        override val displayName: String
            get() = "登录校验失败❌"
    }

    data class LoginCanceledException(override val message: String = "Login canceled") :
        SessionCreatingException(message) {
        override val logLevel: LogLevel = LogLevel.WARN
        override val displayName: String
            get() = "登录被取消🚫"
    }

    data class LoginTimeoutException(override val message: String = "Login timeout") :
        SessionCreatingException(message) {
        override val logLevel: LogLevel = LogLevel.WARN
        override val displayName: String
            get() = "登录超时⏰"
    }

//    data class TokenNotFoundException(override val message: String = "Token not found") :
//        SessionException(message) {
//        override val logLevel: LogLevel = LogLevel.DEBUG
//        override val displayName: String
//            get() = "未找到登录令牌🔑"
//    }

    data class TokenReadException(
        override val message: String = "Failed to read token",
        override val cause: Throwable
    ) : SessionCreatingException(message, cause) {
        override val logLevel: LogLevel = LogLevel.WARN
        override val displayName: String
            get() = "读取本地登录令牌时发生错误📝"
    }
}