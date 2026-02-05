package com.github.jasonskd

import com.github.jasonskd.api.routes.planRoutes
import com.github.jasonskd.api.routes.sessionRoutes
import io.ktor.server.application.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import org.koin.ktor.ext.inject
import service.plan.PlanCreationManagerFactory
import service.session.SessionsManager

fun Application.configureRouting() {
    val sessionsManager by inject<SessionsManager>()
    val planCreationManagerFactory by inject<PlanCreationManagerFactory>()

    routing {
        get("/") {
            call.respondText("Hello World!")
        }

        sessionRoutes(sessionsManager)
        planRoutes(planCreationManagerFactory)
    }
}
