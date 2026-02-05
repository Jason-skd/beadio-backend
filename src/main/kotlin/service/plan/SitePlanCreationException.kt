package service.plan

import util.logger.CustomException
import util.logger.LogLevel

/**
 * 计划创建相关异常
 */
sealed class SitePlanCreationException(
    message: String,
    cause: Throwable? = null
) : CustomException(message, cause) {
    /**
     * 索引越界异常
     * 当 fetchVideos 的索引超出课程列表范围时返回
     */
    class IndexOutOfBoundsException(
        val index: Int,
        val size: Int
    ) : SitePlanCreationException(
        message = "Index $index out of bounds [0, $size)"
    ) {
        override val logLevel = LogLevel.DEBUG
        override val displayName = "索引越界: $index 不在 [0, $size) 范围内"
    }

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
        override val logLevel = LogLevel.ERROR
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
        override val logLevel = LogLevel.ERROR
        override val displayName = "收集课程 $courseName 的视频失败"
    }
}
