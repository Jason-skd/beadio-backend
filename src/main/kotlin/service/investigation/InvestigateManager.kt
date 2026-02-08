package service.investigation

import kotlinx.coroutines.flow.StateFlow

/**
 * 多网站视频信息调查管理器
 * 协调多个 SiteInvestigator 实例，管理整体调查流程
 *
 * start() 为 fire-and-forget：
 * - 立即返回 Result 表示请求是否被接受
 * - 实际工作在后台协程中异步执行
 * - 结果通过 state: StateFlow 呈现
 */
interface InvestigateManager : AutoCloseable {
    /**
     * 当前状态流
     */
    val state: StateFlow<InvestigationState>

    /**
     * 开始调查所有网站的未收集视频
     * @return Result.success 如果请求被接受（状态为 Idle）
     *         Result.failure(InvalidStateException) 如果状态不正确
     */
    fun start(): Result<Unit>
}
