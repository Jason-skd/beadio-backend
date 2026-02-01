package service.plan

import util.logger.CustomException
import util.logger.LogLevel

/**
 * 计划创建相关异常
 * 仅包含业务失败异常，前置条件违反通过 check() 断言
 */
sealed class SitePlanCreationException(
    message: String,
    cause: Throwable? = null
) : CustomException(message, cause) {

    /**
     * 课程收集失败异常
     */
    class CourseFetchFailedException(
        siteName: String,
        cause: Throwable
    ) : SitePlanCreationException(
        message = "Failed to fetch courses for site: $siteName",
        cause = cause
    ) {
        override val logLevel = LogLevel.WARN
        override val displayName = "收集 $siteName 课程失败"
    }

    /**
     * 视频收集失败异常
     */
    class VideoFetchFailedException(
        courseName: String,
        cause: Throwable
    ) : SitePlanCreationException(
        message = "Failed to fetch videos for course: $courseName",
        cause = cause
    ) {
        override val logLevel = LogLevel.WARN
        override val displayName = "收集课程 $courseName 的视频失败"
    }
}
