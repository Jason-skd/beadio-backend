package service.plan

import kotlinx.coroutines.flow.StateFlow

/**
 * 单网站计划创建器
 * 负责收集单个网站的课程和视频
 *
 * 所有方法都是 fire-and-forget：
 * - 立即返回 Result 表示请求是否被接受
 * - 实际工作在后台协程中异步执行
 * - 结果通过 state: StateFlow 呈现
 */
interface SitePlanCreator : AutoCloseable {
    /**
     * 网站名称
     */
    val siteName: String

    /**
     * 当前状态流
     */
    val state: StateFlow<SitePlanCreationState>

    /**
     * 收集该网站的所有课程（内部获取 URL）
     * @return Result.success 如果请求被接受（状态为 Idle）
     *         Result.failure(InvalidStateException) 如果状态不正确
     * 结果通过 state 呈现：CoursesReady 或 Failed
     */
    fun fetchCourses(): Result<Unit>

    /**
     * 根据选中的课程索引收集视频
     * @param selectedIndices 选中的课程索引列表
     * @return Result.success 如果请求被接受（状态为 CoursesReady 且索引有效）
     *         Result.failure(InvalidStateException) 如果状态不正确
     *         Result.failure(IndexOutOfBoundsException) 如果索引越界
     * 结果通过 state 呈现：VideosReady 或 Failed
     */
    fun fetchVideos(selectedIndices: List<Int>): Result<Unit>
}
