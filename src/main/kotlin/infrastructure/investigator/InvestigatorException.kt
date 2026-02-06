package infrastructure.investigator

import util.logger.CustomException
import util.logger.LogLevel

sealed class InvestigatorException(
    override val message: String,
    override val cause: Throwable? = null
) : CustomException(message, cause) {
    class VideoInvestigationFailedException(
        videoName: String,
        override val cause: Throwable
    ) : InvestigatorException(
        message = "Failed to investigate video: $videoName",
        cause = cause
    ) {
        override val logLevel: LogLevel = LogLevel.ERROR
        override val displayName: String = "视频信息收集失败"
    }
}