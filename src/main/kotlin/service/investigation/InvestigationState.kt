package service.investigation

import util.state.FailedState
import util.state.State

sealed class InvestigationState : State {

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
    ) : FailedState, InvestigationState()
}
