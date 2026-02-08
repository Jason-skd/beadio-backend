package service.investigation

import util.logger.CustomException
import util.state.FailedState
import util.state.State

/**
 * InvestigateManager 状态密封类
 */
sealed class InvestigationState : State {
    abstract override val displayName: String

    data object Idle : InvestigationState() {
        override val displayName = "空闲"
    }

    data class Investigating(
        val completed: Int,
        val total: Int
    ) : InvestigationState() {
        override val displayName = "正在收集视频信息 ($completed/$total)"
    }

    data object Completed : InvestigationState() {
        override val displayName = "收集完成"
    }

    data class Failed(
        override val exception: Throwable
    ) : FailedState, InvestigationState() {
        override val displayName: String
            get() = when (exception) {
                is CustomException -> exception.displayName
                else -> exception.message ?: "未知错误"
            }
    }
}
