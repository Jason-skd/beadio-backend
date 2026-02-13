package service.execution

import domain.SupportedSite
import util.state.FailedState
import util.state.State

sealed class ExecutionState : State {

    data object Idle : ExecutionState() {
        override val displayName = "空闲"
    }

    data class Executing(
        val siteStates: Map<SupportedSite, SiteExecutionState>
    ) : ExecutionState() {
        override val displayName = "正在执行播放任务"
    }

    data object Completed : ExecutionState() {
        override val displayName = "播放完成"
    }

    data class Failed(
        override val exception: Throwable
    ) : FailedState, ExecutionState()
}
