package api.routes

import api.CreateInvestigationRequest
import api.InvestigationExceptionResponse
import api.InvestigationGeneralResponse
import io.ktor.http.*
import io.ktor.server.request.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import mu.KotlinLogging
import service.investigation.InvestigateManagerFactory
import service.plan.PlansManager

fun Route.investigationRoutes(factory: InvestigateManagerFactory, plansManager: PlansManager) {
    val logger = KotlinLogging.logger {}

    route("/investigation") {

        // POST /investigation - 创建并启动 Manager
        post {
            val request = call.receive<CreateInvestigationRequest>()

            val plan = plansManager.getPlan(request.planName).getOrElse {
                return@post handleException(logger, call, it, InvestigationExceptionResponse::resolve)
            }
            val manager = factory.create(plan).getOrElse {
                return@post handleException(logger, call, it, InvestigationExceptionResponse::resolve)
            }
            manager.start().getOrElse {
                return@post handleException(logger, call, it, InvestigationExceptionResponse::resolve)
            }
            call.respond(HttpStatusCode.OK, InvestigationGeneralResponse.from(manager.state.value))
        }

        // GET /investigation - 获取状态
        get {
            val state = factory.getState().getOrElse {
                return@get handleException(logger, call, it, InvestigationExceptionResponse::resolve)
            }
            call.respond(HttpStatusCode.OK, InvestigationGeneralResponse.from(state))
        }

        // DELETE /investigation - 关闭
        delete {
            factory.close()
            call.respond(HttpStatusCode.OK)
        }
    }
}
