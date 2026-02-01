package com.github.jasonskd.api.routes

import com.github.jasonskd.api.SessionExceptionResponse
import com.github.jasonskd.api.SessionGeneralResponse
import com.github.jasonskd.api.SessionRouteException
import com.github.jasonskd.api.SessionRouteExceptionResponse
import domain.SupportedSite
import io.ktor.http.*
import io.ktor.server.application.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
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
            val site = requireSupportedSite { return@post }
            logger.info { "Creating session for site: ${site.name}" }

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
            val site = requireSupportedSite { return@get }
            logger.debug { "Getting session state for site: ${site.name}" }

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
            val site = requireSupportedSite { return@post }
            logger.info { "Retrying session for site: ${site.name}" }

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
            logger.info { "Closing all sessions" }
            sessionsManager.close()
            call.respond(HttpStatusCode.OK)
        }
    }
}

private suspend fun handleSessionException(logger: mu.KLogger, call: ApplicationCall, ex: Throwable) {
    when (ex) {
        is SessionRouteException.UnsupportedSiteException -> {
            logger.log(ex)
            call.respond(
                HttpStatusCode.BadRequest,
                SessionRouteExceptionResponse.from(ex)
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
    onUnsupported: () -> Nothing
): SupportedSite {
    val logger = KotlinLogging.logger {}
    val siteName = call.parameters["siteName"]!!
    return SupportedSite.fromName(siteName) ?: run {
        val ex = SessionRouteException.UnsupportedSiteException(siteName)
        logger.log(ex)
        call.respond(
            HttpStatusCode.BadRequest,
            SessionRouteExceptionResponse.from(ex)
        )
        onUnsupported()
    }
}
