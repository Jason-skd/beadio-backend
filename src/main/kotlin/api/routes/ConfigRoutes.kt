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
        get("/exists") {
            call.respond(HttpStatusCode.OK, configService.configExists())
        }
        get {
            configService.getConfig().fold(
                onSuccess = { call.respond(HttpStatusCode.OK, it) },
                onFailure = { handleException(logger, call, it, ConfigExceptionResponse::resolve) }
            )
        }
        put {
            val newConfig = call.receive<Config>()
            configService.updateConfig(newConfig).fold(
                onSuccess = { call.respond(HttpStatusCode.OK, newConfig) },
                onFailure = { handleException(logger, call, it, ConfigExceptionResponse::resolve) }
            )
        }
    }
}
