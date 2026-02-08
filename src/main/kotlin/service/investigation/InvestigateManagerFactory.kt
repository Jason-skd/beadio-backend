package service.investigation

import domain.Plan

/**
 * InvestigateManager 工厂
 * 负责校验 Session 就绪状态、过滤未收集视频并创建 InvestigateManager
 * 管理单例 InvestigateManager 实例
 */
interface InvestigateManagerFactory : AutoCloseable {
    /**
     * 创建 InvestigateManager
     *
     * @param plan 要调查的计划
     * @return Result.success(InvestigateManager) 如果所有 Session 就绪且存在未收集视频
     *         Result.failure(SessionsNotReadyException) 如果有 Session 未就绪
     *         Result.failure(AllVideosCollectedException) 如果所有视频已收集
     *         Result.failure(ManagerAlreadyExistsException) 如果 Manager 已存在
     */
    fun create(plan: Plan): Result<InvestigateManager>

    /**
     * 获取当前 Manager（如果存在）
     *
     * @return 当前 Manager 或 null
     */
    fun getManager(): InvestigateManager?

    /**
     * 获取当前状态
     *
     * @return Result.success(InvestigationState) 如果 Manager 存在
     *         Result.failure(ManagerNotFoundException) 如果 Manager 不存在
     */
    fun getState(): Result<InvestigationState>

    /**
     * 关闭当前 Manager（幂等）
     */
    override fun close()
}
