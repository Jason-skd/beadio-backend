package service.execution

import util.state.FailedState
import util.state.State

/**
 * SiteExecutor 状态密封类
 */
sealed class SiteExecutionState : State {
    abstract override val displayName: String

    data object Idle : SiteExecutionState() {
        override val displayName = "空闲"
    }

    data class Executing(
        val currentVideoName: String,
        val currentVideoWatched: Int,
        val currentVideoDuration: Int,
        val completed: Int,
        val total: Int,
        val siteWatched: Int,
        val siteDuration: Int
    ) : SiteExecutionState() {
        override val displayName = "正在播放 $currentVideoName ($completed/$total)"
    }

    data class Completed(
        val total: Int,
        val siteWatched: Int,
        val siteDuration: Int
    ) : SiteExecutionState() {
        override val displayName = "播放完成 (共 $total 个视频)"
    }

    data class Failed(
        override val displayName: String,
        override val exception: Throwable
    ) : FailedState, SiteExecutionState()
}
