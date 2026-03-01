import di.configModule
import di.executionModule
import di.investigationModule
import di.planModule
import di.sessionModule
import io.ktor.http.*
import io.ktor.serialization.kotlinx.json.*
import io.ktor.server.application.*
import io.ktor.server.netty.*
import io.ktor.server.plugins.contentnegotiation.*
import io.ktor.server.plugins.statuspages.*
import io.ktor.server.response.*
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.koin.ktor.plugin.Koin
import org.koin.logger.slf4jLogger

fun main(args: Array<String>) {
    EngineMain.main(args)
}

fun Application.module() {
    install(ContentNegotiation) {
        json(Json {
            prettyPrint = true
            isLenient = true
        })
    }

    install(StatusPages) {
        exception<Throwable> { call, _ ->
            call.respond(HttpStatusCode.InternalServerError, FallbackErrorResponse("服务器内部错误"))
        }
    }

    install(Koin) {
        slf4jLogger()
        modules(configModule, sessionModule, planModule, investigationModule, executionModule)
    }

    configureRouting()
}

@Serializable
private data class FallbackErrorResponse(val message: String)
