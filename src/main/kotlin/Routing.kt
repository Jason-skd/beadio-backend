import api.routes.*
import io.ktor.server.application.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import org.koin.ktor.ext.inject
import service.execution.ExecuteManagerFactory
import service.investigation.InvestigateManagerFactory
import service.plan.PlanCreationManagerFactory
import service.plan.PlansManager
import service.session.SessionsManager
import service.config.ConfigService

fun Application.configureRouting() {
    val sessionsManager by inject<SessionsManager>()
    val planCreationManagerFactory by inject<PlanCreationManagerFactory>()
    val plansManager by inject<PlansManager>()
    val investigateManagerFactory by inject<InvestigateManagerFactory>()
    val executeManagerFactory by inject<ExecuteManagerFactory>()
    val configService by inject<ConfigService>()

    routing {
        get("/") {
            call.respondText("Hello World!")
        }

        sessionRoutes(sessionsManager)
        planRoutes(planCreationManagerFactory)
        plansRoutes(plansManager)
        investigationRoutes(investigateManagerFactory, plansManager)
        executionRoutes(executeManagerFactory, plansManager)
        breakRoutes(
            sessionsManager,
            planCreationManagerFactory,
            investigateManagerFactory,
            executeManagerFactory
        )
        sitesRoutes()
        configRoutes(configService)
    }
}
