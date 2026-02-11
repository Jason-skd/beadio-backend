package service.execution

import util.logger.CustomException
import util.logger.LogLevel

sealed class ExecutionException(
    message: String,
    cause: Throwable? = null
) : CustomException(message, cause) {

    class AllVideosFinishedException : ExecutionException(
        message = "All videos have been finished"
    ) {
        override val logLevel = LogLevel.DEBUG
        override val displayName = "所有视频已播放完成"
    }

    class ManagerAlreadyExistsException : ExecutionException(
        message = "Execution manager already exists"
    ) {
        override val logLevel = LogLevel.DEBUG
        override val displayName = "执行管理器已存在"
    }

    class ManagerNotFoundException : ExecutionException(
        message = "Execution manager not found"
    ) {
        override val logLevel = LogLevel.DEBUG
        override val displayName = "执行管理器不存在"
    }

    class PlanSaveFailedException(
        cause: Throwable
    ) : ExecutionException(
        message = "Failed to save plan during execution",
        cause = cause
    ) {
        override val logLevel = LogLevel.ERROR
        override val displayName = "执行期间保存计划失败"
    }

    class SiteExecutionFailedException(
        val siteName: String,
        cause: Throwable
    ) : ExecutionException(
        message = "Site execution failed: $siteName",
        cause = cause
    ) {
        override val logLevel = LogLevel.WARN
        override val displayName = "网站 $siteName 执行失败"
    }
}
