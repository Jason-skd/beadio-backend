package service.plan

import domain.SupportedSite
import infrastructure.fetcher.FetchedCourse
import util.state.FailedState
import util.state.State

sealed class PlanCreationState : State {

    data class Idle(
        val sites: List<SupportedSite>
    ) : PlanCreationState() {
        override val displayName = "已初始化"
    }

    data class FetchingCourses(
        val completedSites: List<SupportedSite>,
        val totalSites: Int
    ) : PlanCreationState() {
        override val displayName = "正在收集课程 (${completedSites.size}/$totalSites)"
    }

    data class AwaitingCourseSelection(
        val courses: Map<SupportedSite, List<FetchedCourse>>
    ) : PlanCreationState() {
        override val displayName = "等待课程选择"
    }

    data class FetchingVideos(
        val progress: Map<SupportedSite, Pair<Int, Int>>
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
    ) : FailedState, PlanCreationState()
}
