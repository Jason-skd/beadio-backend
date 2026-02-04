package service.plan

import kotlinx.coroutines.flow.StateFlow

/**
 * 多网站计划创建管理器
 * 协调多个 SitePlanCreator 实例，管理整体计划创建流程
 *
 * 流程:
 * 1. PlanCreationManagerFactory.create(siteNames) - 校验 Session 并创建 Manager
 * 2. fetchAllCourses() - 并行收集所有网站的课程
 * 3. fetchVideos(selection) - 根据选择收集视频
 * 4. savePlan(planName) - 保存计划
 */
interface PlanCreationManager : AutoCloseable {
    /**
     * 当前状态流
     */
    val state: StateFlow<PlanCreationState>

    /**
     * 收集所有网站的课程
     * 各网站并行执行
     *
     * @return Result.success 如果请求被接受（状态为 Idle）
     *         Result.failure(InvalidStateException) 如果状态不正确
     */
    fun fetchAllCourses(): Result<Unit>

    /**
     * 根据选择收集视频
     *
     * @param selection 每个网站选中的课程索引，key 为网站名称，value 为索引列表
     * @return Result.success 如果请求被接受
     *         Result.failure(InvalidStateException) 如果状态不正确
     *         Result.failure(IndexOutOfBoundsException) 如果某个索引越界
     */
    fun fetchVideos(selection: Map<String, List<Int>>): Result<Unit>

    /**
     * 保存计划
     *
     * @param planName 计划名称
     * @return Result.success 如果保存成功
     *         Result.failure(InvalidStateException) 如果状态不正确
     *         Result.failure(PlanSaveFailedException) 如果保存失败
     */
    fun savePlan(planName: String): Result<Unit>
}
