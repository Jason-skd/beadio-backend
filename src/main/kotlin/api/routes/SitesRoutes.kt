package api.routes

import domain.SupportedSite
import io.ktor.http.*
import io.ktor.server.response.*
import io.ktor.server.routing.*

fun Route.sitesRoutes() {
    route("/sites") {
        get() {
            call.respond(
                HttpStatusCode.OK,
                SupportedSite.entries().map { it.name }
            )
        }
    }
}