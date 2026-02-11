package api.routes

import api.CreateExecutionRequest
import api.ExecutionExceptionResponse
import api.ExecutionGeneralResponse
import domain.InvalidStateException
import io.ktor.http.*
import io.ktor.server.application.*
import io.ktor.server.request.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import mu.KLogger
import mu.KotlinLogging
import service.execution.ExecuteManagerFactory
import service.execution.ExecutionException
import service.plan.PlanNotFoundException
import service.plan.PlansManager
import util.logger.log
import util.sessionsCheck.SessionsNotReadyException

fun Route.executionRoutes(factory: ExecuteManagerFactory, plansManager: PlansManager) {
    val logger = KotlinLogging.logger {}

    route("/execution") {

        // POST /execution - 创建并启动 Manager
        post {
            val request = call.receive<CreateExecutionRequest>()

            // Load plan
            plansManager.getPlan(request.planName).fold(
                onSuccess = { plan ->
                    // Create manager
                    factory.create(plan).fold(
                        onSuccess = { manager ->
                            // Auto-start
                            manager.start().fold(
                                onSuccess = {
                                    call.respond(
                                        HttpStatusCode.OK,
                                        ExecutionGeneralResponse.from(manager.state.value)
                                    )
                                },
                                onFailure = { ex ->
                                    handleExecutionException(logger, call, ex)
                                }
                            )
                        },
                        onFailure = { ex ->
                            handleExecutionException(logger, call, ex)
                        }
                    )
                },
                onFailure = { ex ->
                    handleExecutionException(logger, call, ex)
                }
            )
        }

        // GET /execution - 获取状态
        get {
            factory.getState().fold(
                onSuccess = { state ->
                    call.respond(
                        HttpStatusCode.OK,
                        ExecutionGeneralResponse.from(state)
                    )
                },
                onFailure = { ex ->
                    handleExecutionException(logger, call, ex)
                }
            )
        }

        // DELETE /execution - 关闭
        delete {
            factory.close()
            call.respond(HttpStatusCode.OK)
        }
    }
}

private suspend fun handleExecutionException(logger: KLogger, call: ApplicationCall, ex: Throwable) {
    when (ex) {
        is ExecutionException.AllVideosFinishedException -> {
            logger.log(ex)
            call.respond(
                HttpStatusCode.Conflict,
                ExecutionExceptionResponse.from(ex)
            )
        }

        is ExecutionException.ManagerAlreadyExistsException -> {
            logger.log(ex)
            call.respond(
                HttpStatusCode.Conflict,
                ExecutionExceptionResponse.from(ex)
            )
        }

        is ExecutionException.ManagerNotFoundException -> {
            logger.log(ex)
            call.respond(
                HttpStatusCode.NotFound,
                ExecutionExceptionResponse.from(ex)
            )
        }

        is ExecutionException.PlanSaveFailedException -> {
            logger.log(ex)
            call.respond(
                HttpStatusCode.InternalServerError,
                ExecutionExceptionResponse.from(ex)
            )
        }

        is ExecutionException.SiteExecutionFailedException -> {
            logger.log(ex)
            call.respond(
                HttpStatusCode.InternalServerError,
                ExecutionExceptionResponse.from(ex)
            )
        }

        is InvalidStateException -> {
            logger.log(ex)
            call.respond(
                HttpStatusCode.Conflict,
                ExecutionExceptionResponse.from(ex)
            )
        }

        is SessionsNotReadyException -> {
            logger.log(ex)
            call.respond(
                HttpStatusCode.Conflict,
                ExecutionExceptionResponse.from(ex)
            )
        }

        is PlanNotFoundException -> {
            logger.log(ex)
            call.respond(
                HttpStatusCode.NotFound,
                ExecutionExceptionResponse.from(ex)
            )
        }

        else -> throw ex
    }
}
