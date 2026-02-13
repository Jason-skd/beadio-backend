package domain

import util.logger.CustomException
import util.logger.LogLevel

class InvalidStateException(
    val expectedState: String,
    val actualState: String
) : CustomException(
    message = "Invalid state: expected $expectedState, but was $actualState"
) {
    override val logLevel = LogLevel.DEBUG
    override val displayName = "状态不匹配: 期望 $expectedState, 实际 $actualState"
}