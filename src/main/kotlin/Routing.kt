import api.routes.investigationRoutes
import api.routes.planRoutes
import api.routes.plansRoutes
import api.routes.sessionRoutes
import api.routes.sitesRoutes
import io.ktor.server.application.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import org.koin.ktor.ext.inject
import service.investigation.InvestigateManagerFactory
import service.plan.PlanCreationManagerFactory
import service.plan.PlansManager
import service.session.SessionsManager

fun Application.configureRouting() {
    val sessionsManager by inject<SessionsManager>()
    val planCreationManagerFactory by inject<PlanCreationManagerFactory>()
    val plansManager by inject<PlansManager>()
    val investigateManagerFactory by inject<InvestigateManagerFactory>()

    routing {
        get("/") {
            call.respondText("Hello World!")
        }

        sessionRoutes(sessionsManager)
        planRoutes(planCreationManagerFactory)
        plansRoutes(plansManager)
        investigationRoutes(investigateManagerFactory, plansManager)
        sitesRoutes()
    }
}
