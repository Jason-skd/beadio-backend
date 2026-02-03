package service.plan

import domain.SupportedSite

/**
 * PlanCreationManager 工厂
 * 负责校验 Session 就绪状态并创建 PlanCreationManager
 */
interface PlanCreationManagerFactory {
    /**
     * 创建 PlanCreationManager
     *
     * @param sites 要创建计划的网站列表
     * @return Result.success(PlanCreationManager) 如果所有 Session 都就绪
     *         Result.failure(SessionsNotReadyException) 如果有 Session 未就绪
     */
    fun create(sites: List<SupportedSite>): Result<PlanCreationManager>
}