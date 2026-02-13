package service.plan

import util.logger.CustomException
import util.logger.LogLevel

sealed class SitePlanCreationException(
    message: String,
    cause: Throwable? = null
) : CustomException(message, cause) {

    class IndexOutOfBoundsException(
        val index: Int,
        val size: Int
    ) : SitePlanCreationException(
        message = "Index $index out of bounds [0, $size)"
    ) {
        override val logLevel = LogLevel.DEBUG
        override val displayName = "索引越界: $index 不在 [0, $size) 范围内"
    }
}
