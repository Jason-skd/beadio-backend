package api.routes

import api.SessionExceptionResponse
import api.SessionGeneralResponse
import api.UnsupportedSiteException
import api.UnsupportedSiteResponse
import domain.SupportedSite
import io.ktor.http.*
import io.ktor.server.application.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import mu.KLogger
import mu.KotlinLogging
import service.session.SessionManagerException
import service.session.SessionState
import service.session.SessionsManager
import util.logger.log

fun Route.sessionRoutes(sessionsManager: SessionsManager) {
    val logger = KotlinLogging.logger {}

    route("/sessions") {

        // POST /sessions/{siteName}
        post("/{siteName}") {
            val site = requireSupportedSite(logger, call) { return@post }

            sessionsManager.create(site).fold(
                onSuccess = {
                    logger.debug { "Session created successfully for site: ${site.name}" }
                    call.respond(
                        HttpStatusCode.OK,
                        SessionGeneralResponse.from(SessionState.Idle)
                    )
                },
                onFailure = { ex ->
                    handleSessionException(logger, call, ex)
                }
            )
        }

        // GET /sessions/{siteName}
        get("/{siteName}") {
            val site = requireSupportedSite(logger, call) { return@get }

            sessionsManager.getState(site).fold(
                onSuccess = { state ->
                    call.respond(
                        HttpStatusCode.OK,
                        SessionGeneralResponse.from(state)
                    )
                },
                onFailure = { ex ->
                    handleSessionException(logger, call, ex)
                }
            )
        }

        // POST /sessions/{siteName}/retry
        post("/{siteName}/retry") {
            val site = requireSupportedSite(logger, call) { return@post }

            sessionsManager.retry(site).fold(
                onSuccess = {
                    logger.debug { "Session retry initiated for site: ${site.name}" }
                    call.respond(
                        HttpStatusCode.OK,
                        SessionGeneralResponse.from(SessionState.Idle)
                    )
                },
                onFailure = { ex ->
                    handleSessionException(logger, call, ex)
                }
            )
        }

        // DELETE /sessions
        delete {
            sessionsManager.close()
            call.respond(HttpStatusCode.OK)
        }
    }
}

private suspend fun handleSessionException(logger: KLogger, call: ApplicationCall, ex: Throwable) {
    when (ex) {
        is UnsupportedSiteException.UnsupportedSiteException -> {
            logger.log(ex)
            call.respond(
                HttpStatusCode.BadRequest,
                UnsupportedSiteResponse.from(ex)
            )
        }

        is SessionManagerException.SessionAlreadyExistsException -> {
            logger.log(ex)
            call.respond(
                HttpStatusCode.Conflict,
                SessionExceptionResponse.from(ex)
            )
        }

        is SessionManagerException.SessionNotFoundException -> {
            logger.log(ex)
            call.respond(
                HttpStatusCode.NotFound,
                SessionExceptionResponse.from(ex)
            )
        }

        is SessionManagerException.SessionNotReadyException -> {
            logger.log(ex)
            call.respond(
                HttpStatusCode.Conflict,
                SessionExceptionResponse.from(ex)
            )
        }

        else -> throw ex
    }
}

private suspend inline fun RoutingContext.requireSupportedSite(
    logger: KLogger,
    call: ApplicationCall,
    onUnsupported: () -> Nothing
): SupportedSite {
    val siteName = call.parameters["siteName"]!!
    return SupportedSite.fromName(siteName) ?: run {
        handleSessionException(logger, call, UnsupportedSiteException.UnsupportedSiteException(siteName))
        onUnsupported()
    }
}
