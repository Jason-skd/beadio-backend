package util.state

import util.logger.CustomException

interface State {
    val displayName: String
}

interface FailedState : State {
    val exception: Throwable
    override val displayName: String
        get() = (exception as? CustomException)?.displayName
            ?: exception.message
            ?: "未知错误"
}
