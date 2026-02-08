package service.investigation

import kotlinx.coroutines.flow.StateFlow

/**
 * 单网站视频信息调查器
 * 负责对单个网站的所有未收集视频进行信息收集
 *
 * start() 为 fire-and-forget：
 * - 立即返回 Result 表示请求是否被接受
 * - 实际工作在后台协程中异步执行
 * - 结果通过 state: StateFlow 呈现
 */
interface SiteInvestigator : AutoCloseable {
    /**
     * 当前状态流
     */
    val state: StateFlow<SiteInvestigationState>

    /**
     * 开始调查所有未收集的视频
     * @return Result.success 如果请求被接受（状态为 Idle）
     *         Result.failure(InvalidStateException) 如果状态不正确
     */
    fun start(): Result<Unit>
}
