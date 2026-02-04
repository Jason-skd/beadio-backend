package service.plan

import domain.Course
import infrastructure.fetcher.FetchedCourse
import util.state.FailedState
import util.state.State

/**
 * SitePlanCreator 状态密封类
 */
sealed class SitePlanCreationState : State {
    abstract override val displayName: String

    data object Idle : SitePlanCreationState() {
        override val displayName = "空闲"
    }

    data object FetchingCourses : SitePlanCreationState() {
        override val displayName = "正在收集课程"
    }

    data class CoursesReady(
        val courses: List<FetchedCourse>
    ) : SitePlanCreationState() {
        override val displayName = "课程已就绪"
    }

    data class FetchingVideos(
        val completedCourses: Int,
        val totalCourses: Int
    ) : SitePlanCreationState() {
        override val displayName = "正在收集视频 ($completedCourses/$totalCourses)"
    }

    data class VideosReady(
        val courses: List<Course>
    ) : SitePlanCreationState() {
        override val displayName = "视频已就绪"
    }

    data class Failed(
        override val displayName: String,
        override val exception: Throwable
    ) : FailedState, SitePlanCreationState()
}
