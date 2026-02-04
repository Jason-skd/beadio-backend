package domain

import util.logger.CustomException
import util.logger.LogLevel

/**
 * 状态不匹配异常
 * 当操作在不正确的状态下被调用时抛出
 */
class InvalidStateException(
    val expectedState: String,
    val actualState: String
) : CustomException(
    message = "Invalid state: expected $expectedState, but was $actualState"
) {
    override val logLevel = LogLevel.DEBUG
    override val displayName = "状态不匹配: 期望 $expectedState, 实际 $actualState"
}