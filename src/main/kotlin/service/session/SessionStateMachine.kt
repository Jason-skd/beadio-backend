package service.session

import kotlinx.coroutines.flow.StateFlow

/**
 * Session 状态机
 * 管理单个网站的 session 创建和认证流程
 *
 * start() 是 fire-and-forget：
 * - 立即返回 Result 表示请求是否被接受
 * - 实际工作在后台协程中异步执行
 * - 结果通过 state: StateFlow 呈现
 */
interface SessionStateMachine : AutoCloseable {
    val state: StateFlow<SessionState>

    /**
     * 启动 session 创建流程
     * @return Result.success 如果请求被接受（状态为 Idle）
     *         Result.failure(InvalidStateException) 如果状态不正确
     * 结果通过 state 呈现：Ready 或 Failed
     */
    fun start(): Result<Unit>
}