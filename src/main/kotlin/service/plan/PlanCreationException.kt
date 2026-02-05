package service.plan

import domain.SupportedSite
import util.logger.CustomException
import util.logger.LogLevel

/**
 * PlanCreationManager 相关异常
 */
sealed class PlanCreationException(
    message: String,
    cause: Throwable? = null
) : CustomException(message, cause) {

    /**
     * 索引越界异常
     */
    class IndexOutOfBoundsException(
        val siteName: String,
        val index: Int,
        val size: Int
    ) : PlanCreationException(
        message = "Index $index out of bounds [0, $size) for site $siteName"
    ) {
        override val logLevel = LogLevel.DEBUG
        override val displayName = "索引越界: $siteName 的索引 $index 不在 [0, $size) 范围内"
    }

    /**
     * 计划保存失败异常
     */
    class PlanSaveFailedException(
        val planName: String,
        cause: Throwable
    ) : PlanCreationException(
        message = "Failed to save plan: $planName",
        cause = cause
    ) {
        override val logLevel = LogLevel.ERROR
        override val displayName = "保存计划 $planName 失败"
    }

    /**
     * 网站收集失败异常
     */
    class SiteFetchFailedException(
        val siteName: String,
        cause: Throwable
    ) : PlanCreationException(
        message = "Failed to fetch data from site: $siteName",
        cause = cause
    ) {
        override val logLevel = LogLevel.ERROR
        override val displayName = "收集 $siteName 数据失败"
    }

    /**
     * Session 未就绪异常
     * 用于 Factory 创建 PlanCreationManager 时，部分 Session 未就绪的情况
     */
    class SessionsNotReadyException(
        val notReadySites: List<SupportedSite>
    ) : PlanCreationException(
        message = "Sessions not ready for sites: ${notReadySites.joinToString(", ") { it.name }}"
    ) {
        override val logLevel = LogLevel.DEBUG
        override val displayName = "以下网站的 Session 未就绪: ${notReadySites.joinToString(", ") { it.name }}"
    }

    /**
     * 计划创建管理器已存在异常
     */
    class ManagerAlreadyExistsException : PlanCreationException(
        message = "Plan creation manager already exists"
    ) {
        override val logLevel = LogLevel.DEBUG
        override val displayName = "计划创建器已存在"
    }

    /**
     * 计划创建管理器不存在异常
     */
    class ManagerNotFoundException : PlanCreationException(
        message = "Plan creation manager not found"
    ) {
        override val logLevel = LogLevel.DEBUG
        override val displayName = "计划创建器不存在"
    }
}
