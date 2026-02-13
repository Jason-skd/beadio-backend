package api.routes

import api.SessionExceptionResponse
import api.SessionGeneralResponse
import api.UnsupportedSiteException
import api.UnsupportedSiteResponse
import domain.SupportedSite
import io.ktor.http.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import mu.KLogger
import mu.KotlinLogging
import service.session.SessionState
import service.session.SessionsManager
import util.logger.CustomException
import util.logger.log

fun Route.sessionRoutes(sessionsManager: SessionsManager) {
    val logger = KotlinLogging.logger {}

    route("/sessions") {

        // POST /sessions/{siteName}
        post("/{siteName}") {
            val site = requireSupportedSite(logger, call) { return@post }

            sessionsManager.create(site).getOrElse {
                return@post handleSessionException(logger, call, it)
            }
            call.respond(HttpStatusCode.OK, SessionGeneralResponse.from(SessionState.Idle))
        }

        // GET /sessions/{siteName}
        get("/{siteName}") {
            val site = requireSupportedSite(logger, call) { return@get }

            val state = sessionsManager.getState(site).getOrElse {
                return@get handleSessionException(logger, call, it)
            }
            call.respond(HttpStatusCode.OK, SessionGeneralResponse.from(state))
        }

        // POST /sessions/{siteName}/retry
        post("/{siteName}/retry") {
            val site = requireSupportedSite(logger, call) { return@post }

            sessionsManager.retry(site).getOrElse {
                return@post handleSessionException(logger, call, it)
            }
            call.respond(HttpStatusCode.OK, SessionGeneralResponse.from(SessionState.Idle))
        }

        // DELETE /sessions
        delete {
            sessionsManager.close()
            call.respond(HttpStatusCode.OK)
        }
    }
}

private suspend fun handleSessionException(logger: KLogger, call: RoutingCall, ex: Throwable) {
    if (ex is UnsupportedSiteException) {
        logger.log(ex)
        call.respond(HttpStatusCode.BadRequest, UnsupportedSiteResponse.from(ex))
        return
    }

    val (statusCode, response) = SessionExceptionResponse.resolve(ex) ?: throw ex
    (ex as? CustomException)?.let { logger.log(it) }
    call.respond(statusCode, response)
}

private suspend inline fun RoutingContext.requireSupportedSite(
    logger: KLogger,
    call: RoutingCall,
    onUnsupported: () -> Nothing
): SupportedSite {
    val siteName = call.parameters["siteName"]!!
    return SupportedSite.fromName(siteName) ?: run {
        handleSessionException(logger, call, UnsupportedSiteException.UnsupportedSiteException(siteName))
        onUnsupported()
    }
}
