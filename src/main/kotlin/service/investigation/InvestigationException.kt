package service.investigation

import util.logger.CustomException
import util.logger.LogLevel

/**
 * InvestigateManager 相关异常
 * 包含 Factory 层抛出的管理器生命周期异常和保存异常
 */
sealed class InvestigationException(
    message: String,
    cause: Throwable? = null
) : CustomException(message, cause) {

    /**
     * 所有视频信息已收集完成异常
     */
    class AllVideosCollectedException : InvestigationException(
        message = "All videos have been collected"
    ) {
        override val logLevel = LogLevel.DEBUG
        override val displayName = "所有视频信息已收集完成"
    }

    /**
     * 管理器已存在异常
     */
    class ManagerAlreadyExistsException : InvestigationException(
        message = "Investigation manager already exists"
    ) {
        override val logLevel = LogLevel.DEBUG
        override val displayName = "调查管理器已存在"
    }

    /**
     * 管理器不存在异常
     */
    class ManagerNotFoundException : InvestigationException(
        message = "Investigation manager not found"
    ) {
        override val logLevel = LogLevel.DEBUG
        override val displayName = "调查管理器不存在"
    }

    /**
     * 计划保存失败异常
     */
    class PlanSaveFailedException(
        cause: Throwable
    ) : InvestigationException(
        message = "Failed to save plan during investigation",
        cause = cause
    ) {
        override val logLevel = LogLevel.ERROR
        override val displayName = "调查期间保存计划失败"
    }
}
