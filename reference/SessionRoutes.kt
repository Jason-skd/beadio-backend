package com.github.jason_skd.api.routes

import com.github.jason_skd.api.dto.ErrorDetail
import com.github.jason_skd.api.dto.ErrorResponse
import com.github.jason_skd.api.dto.SessionResponse
import com.github.jason_skd.domain.SupportedSite
import com.github.jason_skd.service.authentication.SessionManager
import com.github.jason_skd.service.authentication.SessionState
import io.ktor.http.*
import io.ktor.server.response.*
import io.ktor.server.routing.*

fun Route.sessionRoutes(sessionManager: SessionManager) {
    route("/sessions") {
        post("{siteName}") {
            val siteName = call.parameters["siteName"] ?: ""
            val supportedSite = SupportedSite.fromName(siteName)
                ?: return@post call.respond(
                    HttpStatusCode.BadRequest,
                    ErrorResponse(siteName, ErrorDetail("UNSUPPORTED_SITE", "Unsupported site: $siteName"))
                )
            when (sessionManager.createSession(supportedSite)) {
                true -> call.respond(
                    HttpStatusCode.Created,
                    SessionResponse(siteName, "Start to create session $siteName...")
                )

                false -> call.respond(
                    HttpStatusCode.Conflict,
                    ErrorResponse(
                        siteName,
                        ErrorDetail("SESSION_ALREADY_EXISTS", "The session $siteName already exists")
                    )
                )
            }
        }

        get("{siteName}") {
            val siteName = call.parameters["siteName"] ?: ""
            when (val sessionState = sessionManager.getStatus(siteName)) {
                null -> {
                    call.respond(
                        HttpStatusCode.NotFound,
                        ErrorResponse(siteName, ErrorDetail("SESSION_NOT_FOUND", "Session $siteName not found"))
                    )
                }

                is SessionState.Ready -> {
                    call.respond(
                        HttpStatusCode.OK,
                        SessionResponse(siteName, "Session $siteName is ready.")
                    )
                }

                is SessionState.Failed -> {
                    call.respond(
                        HttpStatusCode.ServiceUnavailable,
                        ErrorResponse(siteName, ErrorDetail("SESSION_CREATION_FAILED", sessionState.error.message))
                    )
                }

                is SessionState.Process -> {
                    call.respond(
                        HttpStatusCode.Accepted,
                        SessionResponse(siteName, sessionState.message)
                    )
                }
            }
        }

        put("/{siteName}") {
            val siteName = call.parameters["siteName"] ?: ""
            when (sessionManager.retry(siteName)) {
                null -> call.respond(
                    HttpStatusCode.NotFound,
                    ErrorResponse("siteName", ErrorDetail("SESSION_NOT_FOUND", "Session $siteName not found"))
                )

                else -> call.respond(
                    HttpStatusCode.Accepted,
                    SessionResponse(siteName, "Retry to create $siteName session...")
                )
            }
        }
    }
}