package service.execution

import util.logger.CustomException
import util.state.FailedState
import util.state.State

/**
 * ExecuteManager 状态密封类
 */
sealed class ExecutionState : State {
    abstract override val displayName: String

    data object Idle : ExecutionState() {
        override val displayName = "空闲"
    }

    data class Executing(
        val siteStates: Map<String, SiteExecutionState>
    ) : ExecutionState() {
        override val displayName = "正在执行播放任务"
    }

    data object Completed : ExecutionState() {
        override val displayName = "播放完成"
    }

    data class Failed(
        override val exception: Throwable
    ) : FailedState, ExecutionState() {
        override val displayName: String
            get() = when (exception) {
                is CustomException -> exception.displayName
                else -> exception.message ?: "未知错误"
            }
    }
}
