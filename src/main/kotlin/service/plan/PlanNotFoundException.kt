package service.plan

import util.logger.CustomException
import util.logger.LogLevel

class PlanNotFoundException(val planName: String) : CustomException("Plan not found: $planName") {
    override val logLevel = LogLevel.DEBUG
    override val displayName = "计划不存在: $planName"
}
