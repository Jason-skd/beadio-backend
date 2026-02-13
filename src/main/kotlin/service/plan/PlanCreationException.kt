package service.plan

import util.logger.CustomException
import util.logger.LogLevel

sealed class PlanCreationException(
    message: String,
    cause: Throwable? = null
) : CustomException(message, cause) {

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

    class ManagerAlreadyExistsException : PlanCreationException(
        message = "Plan creation manager already exists"
    ) {
        override val logLevel = LogLevel.DEBUG
        override val displayName = "计划创建器已存在"
    }

    class ManagerNotFoundException : PlanCreationException(
        message = "Plan creation manager not found"
    ) {
        override val logLevel = LogLevel.DEBUG
        override val displayName = "计划创建器不存在"
    }
}
