package service.session

import infrastructure.session.SessionCreatingException
import infrastructure.session.SessionHost
import util.state.FailedState
import util.state.State

sealed class SessionState : State {
    abstract override val displayName: String

    data object Idle : SessionState() {
        override val displayName: String
            get() = "初始化Session链接中...🀄️"
    }

    data object CheckingToken : SessionState() {
        override val displayName: String
            get() = "检查本地登录令牌中...🔍"
    }

    data object ValidatingSession : SessionState() {
        override val displayName: String
            get() = "验证登录状态中...🔐"
    }

    data object Authenticating : SessionState() {
        override val displayName: String
            get() = "请在打开的浏览器中完成登录...📌"
    }

    data class Ready(val sessionHost: SessionHost) : SessionState() {
        override val displayName: String
            get() = "Session已准备就绪!🎉"
    }

    data class Failed(override val exception: Throwable) : FailedState, SessionState() {
        override val displayName: String
            get() = when (exception) {
                is SessionCreatingException -> exception.displayName
                else -> exception.message ?: "未知错误!"
            }
    }
}