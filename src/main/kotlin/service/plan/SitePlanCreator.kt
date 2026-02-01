package service.plan

import kotlinx.coroutines.flow.StateFlow

/**
 * 单网站计划创建器
 * 负责收集单个网站的课程和视频
 *
 * 所有方法都是 fire-and-forget，结果通过 state 呈现
 */
interface SitePlanCreator : AutoCloseable {
    /**
     * 当前状态流
     */
    val state: StateFlow<SitePlanCreationState>

    /**
     * 收集该网站的所有课程
     * 前置条件：state 必须是 Idle
     * 结果通过 state 呈现：CoursesReady 或 Failed
     */
    suspend fun fetchCourses(coursePageUrl: String)

    /**
     * 根据选中的课程索引收集视频
     * 前置条件：state 必须是 CoursesReady，indices 必须有效
     * 结果通过 state 呈现：VideosReady 或 Failed
     * @param selectedIndices 选中的课程索引列表
     */
    suspend fun fetchVideos(selectedIndices: List<Int>)
}
