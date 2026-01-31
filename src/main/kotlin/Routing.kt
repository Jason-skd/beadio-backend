package com.github.jasonskd

import com.github.jasonskd.api.routes.sessionRoutes
import io.ktor.server.application.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import org.koin.ktor.ext.inject
import service.session.SessionsManager

fun Application.configureRouting() {
    val sessionsManager by inject<SessionsManager>()

    routing {
        get("/") {
            call.respondText("Hello World!")
        }

        sessionRoutes(sessionsManager)
    }
}
