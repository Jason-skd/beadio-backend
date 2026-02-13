package service.investigation

import infrastructure.investigator.VideoData
import util.state.FailedState
import util.state.State

sealed class SiteInvestigationState : State {

    data object Idle : SiteInvestigationState() {
        override val displayName = "空闲"
    }

    data class Investigating(
        val completed: Int,
        val total: Int,
        val results: Map<String, Map<String, VideoData>>
    ) : SiteInvestigationState() {
        override val displayName = "正在收集视频信息 ($completed/$total)"
    }

    data class Completed(
        val results: Map<String, Map<String, VideoData>>
    ) : SiteInvestigationState() {
        override val displayName = "收集完成"
    }

    data class Failed(
        override val exception: Throwable,
        val results: Map<String, Map<String, VideoData>>
    ) : FailedState, SiteInvestigationState()
}
