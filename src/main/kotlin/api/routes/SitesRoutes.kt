package api.routes

import domain.SupportedSite
import io.ktor.http.HttpStatusCode
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.get
import io.ktor.server.routing.route

fun Route.sitesRoutes(){
    route("/sites") {
        get() {
            call.respond(
                HttpStatusCode.OK,
                SupportedSite.entries().map { it.name }
            )
        }
    }
}