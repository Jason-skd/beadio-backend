package service.execution

import util.logger.CustomException
import util.logger.LogLevel

sealed class SiteExecutionException(
    message: String,
    cause: Throwable? = null
) : CustomException(message, cause) {

    class VideoPlaybackFailedException(
        val videoName: String,
        cause: Throwable
    ) : SiteExecutionException(
        message = "Failed to play video: $videoName",
        cause = cause
    ) {
        override val logLevel = LogLevel.WARN
        override val displayName = "视频 $videoName 播放失败"
    }

    class VideoInvestigationFailedException(
        val videoName: String,
        cause: Throwable
    ) : SiteExecutionException(
        message = "Failed to investigate video during execution: $videoName",
        cause = cause
    ) {
        override val logLevel = LogLevel.WARN
        override val displayName = "视频 $videoName 信息收集失败"
    }
}
