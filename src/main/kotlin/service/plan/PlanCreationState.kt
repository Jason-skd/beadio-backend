package service.plan

import infrastructure.fetcher.FetchedCourse
import util.state.FailedState
import util.state.State

/**
 * PlanCreationManager 状态密封类
 * 管理多网站计划创建的整体状态
 */
sealed class PlanCreationState : State {
    abstract override val displayName: String

    data class Idle(
        val siteNames: List<String>
    ) : PlanCreationState() {
        override val displayName = "已初始化"
    }

    data class FetchingCourses(
        val completedSites: List<String>,
        val totalSites: Int
    ) : PlanCreationState() {
        override val displayName = "正在收集课程 (${completedSites.size}/$totalSites)"
    }

    data class AwaitingCourseSelection(
        val courses: Map<String, List<FetchedCourse>>
    ) : PlanCreationState() {
        override val displayName = "等待课程选择"
    }

    data class FetchingVideos(
        val progress: Map<String, Pair<Int, Int>>
    ) : PlanCreationState() {
        override val displayName: String
            get() {
                val total = progress.values.sumOf { it.second }
                val completed = progress.values.sumOf { it.first }
                return "正在收集视频 ($completed/$total)"
            }
    }

    data object AwaitingPlanSave : PlanCreationState() {
        override val displayName = "等待保存计划"
    }

    data class Completed(
        val planName: String
    ) : PlanCreationState() {
        override val displayName = "已完成"
    }

    data class Failed(
        override val exception: Throwable
    ) : FailedState, PlanCreationState() {
        override val displayName: String
            get() = when (exception) {
                is PlanCreationException -> exception.displayName
                is SitePlanCreationException -> exception.displayName
                else -> exception.message ?: "未知错误"
            }
    }
}
