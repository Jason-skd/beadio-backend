package service.session

import domain.SupportedSite
import infrastructure.session.SessionHost

interface SessionsManager : AutoCloseable {
    fun create(site: SupportedSite): Result<Unit>
    fun getState(site: SupportedSite): Result<SessionState>
    fun retry(site: SupportedSite): Result<Unit>
    fun getSessionHost(site: SupportedSite): Result<SessionHost>
}