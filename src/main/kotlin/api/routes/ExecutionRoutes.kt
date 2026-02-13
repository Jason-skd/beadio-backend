package api.routes

import api.CreateExecutionRequest
import api.ExecutionExceptionResponse
import api.ExecutionGeneralResponse
import io.ktor.http.*
import io.ktor.server.request.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import mu.KotlinLogging
import service.execution.ExecuteManagerFactory
import service.plan.PlansManager

fun Route.executionRoutes(factory: ExecuteManagerFactory, plansManager: PlansManager) {
    val logger = KotlinLogging.logger {}

    route("/execution") {

        // POST /execution - 创建并启动 Manager
        post {
            val request = call.receive<CreateExecutionRequest>()

            val plan = plansManager.getPlan(request.planName).getOrElse {
                return@post handleException(logger, call, it, ExecutionExceptionResponse::resolve)
            }
            val manager = factory.create(plan).getOrElse {
                return@post handleException(logger, call, it, ExecutionExceptionResponse::resolve)
            }
            manager.start().getOrElse {
                return@post handleException(logger, call, it, ExecutionExceptionResponse::resolve)
            }
            call.respond(HttpStatusCode.OK, ExecutionGeneralResponse.from(manager.state.value))
        }

        // GET /execution - 获取状态
        get {
            val state = factory.getState().getOrElse {
                return@get handleException(logger, call, it, ExecutionExceptionResponse::resolve)
            }
            call.respond(HttpStatusCode.OK, ExecutionGeneralResponse.from(state))
        }

        // DELETE /execution - 关闭
        delete {
            factory.close()
            call.respond(HttpStatusCode.OK)
        }
    }
}
