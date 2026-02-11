package infrastructure.player

import util.logger.CustomException
import util.logger.LogLevel

sealed class PlaybackException(
    message: String,
    cause: Throwable? = null
) : CustomException(message, cause) {

    class PlayButtonNotFoundException(
        cause: Throwable? = null
    ) : PlaybackException(
        message = "Play button not found on page",
        cause = cause
    ) {
        override val logLevel = LogLevel.WARN
        override val displayName = "播放按钮未找到"
    }
}
