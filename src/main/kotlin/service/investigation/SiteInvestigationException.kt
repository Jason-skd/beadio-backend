package service.investigation

import util.logger.CustomException
import util.logger.LogLevel

/**
 * SiteInvestigator 相关异常
 */
sealed class SiteInvestigationException(
    message: String,
    cause: Throwable? = null
) : CustomException(message, cause) {

    /**
     * 单个视频信息收集失败异常
     */
    class VideoInvestigationFailedException(
        val videoName: String,
        cause: Throwable
    ) : SiteInvestigationException(
        message = "Failed to investigate video: $videoName",
        cause = cause
    ) {
        override val logLevel = LogLevel.WARN
        override val displayName = "视频 $videoName 信息收集失败"
    }
}
