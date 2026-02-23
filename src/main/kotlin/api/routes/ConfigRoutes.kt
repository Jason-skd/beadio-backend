package api.routes

import api.ConfigExceptionResponse
import domain.Config
import io.ktor.http.*
import io.ktor.server.request.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import mu.KotlinLogging
import service.config.ConfigService

fun Route.configRoutes(configService: ConfigService) {
    val logger = KotlinLogging.logger {}

    route("/config") {
        get("/browsers") {
            call.respond(HttpStatusCode.OK, configService.getAvailableBrowserChannels())
        }
        get {
            call.respond(HttpStatusCode.OK, configService.getConfig())
        }
        put {
            val newConfig = call.receive<Config>()
            configService.updateConfig(newConfig).fold(
                onSuccess = { call.respond(HttpStatusCode.OK, configService.getConfig()) },
                onFailure = { handleException(logger, call, it, ConfigExceptionResponse::resolve) }
            )
        }
    }
}
