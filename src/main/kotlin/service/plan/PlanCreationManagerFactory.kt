package service.plan

import domain.SupportedSite

/**
 * PlanCreationManager 工厂
 * 负责校验 Session 就绪状态并创建 PlanCreationManager
 * 管理单例 PlanCreationManager 实例
 */
interface PlanCreationManagerFactory : AutoCloseable {
    /**
     * 创建 PlanCreationManager
     *
     * @param sites 要创建计划的网站列表
     * @return Result.success(PlanCreationManager) 如果所有 Session 都就绪
     *         Result.failure(SessionsNotReadyException) 如果有 Session 未就绪
     *         Result.failure(ManagerAlreadyExistsException) 如果 Manager 已存在
     */
    fun create(sites: List<SupportedSite>): Result<PlanCreationManager>

    /**
     * 获取当前 Manager（如果存在）
     *
     * @return 当前 Manager 或 null
     */
    fun getManager(): PlanCreationManager?

    /**
     * 获取当前状态
     *
     * @return Result.success(PlanCreationState) 如果 Manager 存在
     *         Result.failure(ManagerNotFoundException) 如果 Manager 不存在
     */
    fun getState(): Result<PlanCreationState>

    /**
     * 关闭当前 Manager（幂等）
     */
    override fun close()
}
