package service.plan

import domain.SupportedSite
import kotlinx.coroutines.flow.StateFlow
import util.state.Closeable

/**
 * 单网站计划创建器
 * 负责收集单个网站的课程和视频
 *
 * 所有方法都是 fire-and-forget：
 * - 立即返回 Result 表示请求是否被接受
 * - 实际工作在后台协程中异步执行
 * - 结果通过 state: StateFlow 呈现
 */
interface SitePlanCreator : Closeable {
    val site: SupportedSite
    val state: StateFlow<SitePlanCreationState>
    fun fetchCourses(): Result<Unit>
    fun fetchVideos(selectedIndices: List<Int>): Result<Unit>
}
