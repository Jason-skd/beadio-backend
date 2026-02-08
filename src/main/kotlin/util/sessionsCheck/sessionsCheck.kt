package util.sessionsCheck

import domain.SupportedSite
import infrastructure.session.SessionHost
import service.session.SessionsManager

fun sessionsCheck(sessionsManager: SessionsManager, siteNames: List<String>): Result<Map<SupportedSite, SessionHost>> {
    val notReadySites = mutableListOf<SupportedSite>()
    val readySites = mutableMapOf<SupportedSite, SessionHost>()

    for (siteName in siteNames) {
        val site = SupportedSite.fromName(siteName) ?: continue

        val sessionHost = sessionsManager.getSessionHost(site).getOrElse {
            notReadySites.add(site)
            continue
        }

        readySites[site] = sessionHost
    }

    return if (notReadySites.isNotEmpty()) {
        Result.failure(SessionsNotReadyException(notReadySites))
    } else {
        Result.success(readySites)
    }
}