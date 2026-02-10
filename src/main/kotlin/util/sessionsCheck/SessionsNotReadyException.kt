package util.sessionsCheck

import domain.SupportedSite
import util.logger.CustomException
import util.logger.LogLevel

class SessionsNotReadyException(val notReadySites: List<SupportedSite>) : CustomException(
    message = "Sessions not ready for sites: ${notReadySites.joinToString(", ") { it.name }}"
) {
    override val logLevel = LogLevel.DEBUG
    override val displayName = "以下网站的 Session 未就绪: ${notReadySites.joinToString(", ") { it.name }}"
}