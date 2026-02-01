package infrastructure.fetcher

import util.logger.CustomException
import util.logger.LogLevel

sealed class FetcherException(
    override val message: String,
    override val cause: Throwable? = null
) : CustomException(message, cause) {

    class CourseFetchFailedException(
        siteName: String,
        override val cause: Throwable
    ) : FetcherException(
        message = "Failed to fetch courses from $siteName",
        cause = cause
    ) {
        override val logLevel: LogLevel = LogLevel.ERROR
        override val displayName: String = "收集 $siteName 课程失败"
    }

    class VideoFetchFailedException(
        courseName: String,
        override val cause: Throwable
    ) : FetcherException(
        message = "Failed to fetch videos from course: $courseName",
        cause = cause
    ) {
        override val logLevel: LogLevel = LogLevel.ERROR
        override val displayName: String = "收集课程 $courseName 的视频失败"
    }
}
