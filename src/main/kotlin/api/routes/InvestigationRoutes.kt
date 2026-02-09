package api.routes

import api.CreateInvestigationRequest
import api.InvestigationExceptionResponse
import api.InvestigationGeneralResponse
import domain.InvalidStateException
import io.ktor.http.*
import io.ktor.server.application.*
import io.ktor.server.request.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import mu.KLogger
import mu.KotlinLogging
import service.investigation.InvestigateManagerFactory
import service.investigation.InvestigationException
import service.plan.PlanNotFoundException
import service.plan.PlansManager
import util.logger.log
import util.sessionsCheck.SessionsNotReadyException

fun Route.investigationRoutes(factory: InvestigateManagerFactory, plansManager: PlansManager) {
    val logger = KotlinLogging.logger {}

    route("/investigation") {

        // POST /investigation - 创建并启动 Manager
        post {
            val request = call.receive<CreateInvestigationRequest>()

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
                                        InvestigationGeneralResponse.from(manager.state.value)
                                    )
                                },
                                onFailure = { ex ->
                                    handleInvestigationException(logger, call, ex)
                                }
                            )
                        },
                        onFailure = { ex ->
                            handleInvestigationException(logger, call, ex)
                        }
                    )
                },
                onFailure = { ex ->
                    handleInvestigationException(logger, call, ex)
                }
            )
        }

        // GET /investigation - 获取状态
        get {
            factory.getState().fold(
                onSuccess = { state ->
                    call.respond(
                        HttpStatusCode.OK,
                        InvestigationGeneralResponse.from(state)
                    )
                },
                onFailure = { ex ->
                    handleInvestigationException(logger, call, ex)
                }
            )
        }

        // DELETE /investigation - 关闭
        delete {
            factory.close()
            call.respond(HttpStatusCode.OK)
        }
    }
}

private suspend fun handleInvestigationException(logger: KLogger, call: ApplicationCall, ex: Throwable) {
    when (ex) {
        is InvestigationException.AllVideosCollectedException -> {
            logger.log(ex)
            call.respond(
                HttpStatusCode.Conflict,
                InvestigationExceptionResponse.from(ex)
            )
        }

        is InvestigationException.ManagerAlreadyExistsException -> {
            logger.log(ex)
            call.respond(
                HttpStatusCode.Conflict,
                InvestigationExceptionResponse.from(ex)
            )
        }

        is InvestigationException.ManagerNotFoundException -> {
            logger.log(ex)
            call.respond(
                HttpStatusCode.NotFound,
                InvestigationExceptionResponse.from(ex)
            )
        }

        is InvestigationException.PlanSaveFailedException -> {
            logger.log(ex)
            call.respond(
                HttpStatusCode.InternalServerError,
                InvestigationExceptionResponse.from(ex)
            )
        }

        is InvalidStateException -> {
            logger.log(ex)
            call.respond(
                HttpStatusCode.Conflict,
                InvestigationExceptionResponse.from(ex)
            )
        }

        is SessionsNotReadyException -> {
            logger.log(ex)
            call.respond(
                HttpStatusCode.Conflict,
                InvestigationExceptionResponse.from(ex)
            )
        }

        is PlanNotFoundException -> {
            logger.log(ex)
            call.respond(
                HttpStatusCode.NotFound,
                InvestigationExceptionResponse.from(ex)
            )
        }

        else -> throw ex
    }
}
