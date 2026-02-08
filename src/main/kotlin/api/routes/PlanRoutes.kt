package api.routes

import api.CreatePlanRequest
import api.DeletePlanRequest
import api.FetchVideosRequest
import api.PlanExceptionResponse
import api.PlanGeneralResponse
import api.SavePlanRequest
import api.UnsupportedSiteException
import api.UnsupportedSiteResponse
import domain.InvalidStateException
import domain.SupportedSite
import io.ktor.http.*
import io.ktor.server.application.*
import io.ktor.server.request.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import mu.KLogger
import mu.KotlinLogging
import service.plan.PlanCreationException
import service.plan.PlanCreationManagerFactory
import service.plan.PlanNotFoundException
import service.plan.PlansManager
import service.plan.SitePlanCreationException
import util.sessionsCheck.SessionsNotReadyException
import util.logger.log

fun Route.planRoutes(factory: PlanCreationManagerFactory) {
    val logger = KotlinLogging.logger {}

    route("/plans/new") {

        // POST /plans/new - 创建 Manager
        post {
            val request = call.receive<CreatePlanRequest>()

            val sites = mutableListOf<SupportedSite>()
            for (siteName in request.sites) {
                val site = SupportedSite.fromName(siteName)
                if (site == null) {
                    handlePlanException(logger, call, UnsupportedSiteException.UnsupportedSiteException(siteName))
                    return@post
                }
                sites.add(site)
            }

            factory.create(sites).fold(
                onSuccess = {
                    call.respond(
                        HttpStatusCode.OK,
                        PlanGeneralResponse.from(it.state.value)
                    )
                },
                onFailure = { ex ->
                    handlePlanException(logger, call, ex)
                }
            )
        }

        // GET /plans/new - 获取状态
        get {

            factory.getState().fold(
                onSuccess = { state ->
                    call.respond(
                        HttpStatusCode.OK,
                        PlanGeneralResponse.from(state)
                    )
                },
                onFailure = { ex ->
                    handlePlanException(logger, call, ex)
                }
            )
        }

        // POST /plans/new/courses - 收集课程
        post("/courses") {

            val manager = factory.getManager()
            if (manager == null) {
                val ex = PlanCreationException.ManagerNotFoundException()
                logger.log(ex)
                call.respond(
                    HttpStatusCode.NotFound,
                    PlanExceptionResponse.from(ex)
                )
                return@post
            }

            manager.fetchAllCourses().fold(
                onSuccess = {
                    logger.debug { "Course fetch initiated" }
                    call.respond(
                        HttpStatusCode.OK,
                        PlanGeneralResponse.from(manager.state.value)
                    )
                },
                onFailure = { ex ->
                    handlePlanException(logger, call, ex)
                }
            )
        }

        // POST /plans/new/videos - 收集视频
        post("/videos") {
            val request = call.receive<FetchVideosRequest>()

            val manager = factory.getManager()
            if (manager == null) {
                val ex = PlanCreationException.ManagerNotFoundException()
                logger.log(ex)
                call.respond(
                    HttpStatusCode.NotFound,
                    PlanExceptionResponse.from(ex)
                )
                return@post
            }

            manager.fetchVideos(request.selection).fold(
                onSuccess = {
                    call.respond(
                        HttpStatusCode.OK,
                        PlanGeneralResponse.from(manager.state.value)
                    )
                },
                onFailure = { ex ->
                    handlePlanException(logger, call, ex)
                }
            )
        }

        // PUT /plans/new - 保存计划
        put {
            val request = call.receive<SavePlanRequest>()

            val manager = factory.getManager()
            if (manager == null) {
                val ex = PlanCreationException.ManagerNotFoundException()
                logger.log(ex)
                call.respond(
                    HttpStatusCode.NotFound,
                    PlanExceptionResponse.from(ex)
                )
                return@put
            }

            manager.savePlan(request.planName).fold(
                onSuccess = {
                    call.respond(
                        HttpStatusCode.OK,
                        PlanGeneralResponse.from(manager.state.value)
                    )
                },
                onFailure = { ex ->
                    handlePlanException(logger, call, ex)
                }
            )
        }

        // DELETE /plans/new - 关闭
        delete {
            factory.close()
            call.respond(HttpStatusCode.OK)
        }
    }
}

fun Route.plansRoutes(plansManager: PlansManager) {
    val logger = KotlinLogging.logger {}

    route("/plans") {
        // GET /plans - 获取所有计划名称
        get {
            val names = plansManager.getAllPlanNames()
            call.respond(HttpStatusCode.OK, names)
        }

        // DELETE /plans - 删除计划
        delete {
            val request = call.receive<DeletePlanRequest>()

            plansManager.deletePlan(request.planName).fold(
                onSuccess = {
                    call.respond(HttpStatusCode.OK)
                },
                onFailure = { ex ->
                    handlePlanException(logger, call, ex)
                }
            )
        }
    }
}

private suspend fun handlePlanException(logger: KLogger, call: ApplicationCall, ex: Throwable) {
    when (ex) {
        is UnsupportedSiteException.UnsupportedSiteException -> {
            logger.log(ex)
            call.respond(
                HttpStatusCode.BadRequest,
                UnsupportedSiteResponse.from(ex)
            )
        }

        is PlanCreationException.ManagerAlreadyExistsException -> {
            logger.log(ex)
            call.respond(
                HttpStatusCode.Conflict,
                PlanExceptionResponse.from(ex)
            )
        }

        is PlanCreationException.ManagerNotFoundException -> {
            logger.log(ex)
            call.respond(
                HttpStatusCode.NotFound,
                PlanExceptionResponse.from(ex)
            )
        }

        is SessionsNotReadyException -> {
            logger.log(ex)
            call.respond(
                HttpStatusCode.Conflict,
                PlanExceptionResponse.from(ex)
            )
        }

        is PlanCreationException.PlanSaveFailedException -> {
            logger.log(ex)
            call.respond(
                HttpStatusCode.InternalServerError,
                PlanExceptionResponse.from(ex)
            )
        }

        is InvalidStateException -> {
            logger.log(ex)
            call.respond(
                HttpStatusCode.Conflict,
                PlanExceptionResponse.from(ex)
            )
        }

        // SitePlanCreationException 穿透
        is SitePlanCreationException.IndexOutOfBoundsException -> {
            logger.log(ex)
            call.respond(
                HttpStatusCode.BadRequest,
                PlanExceptionResponse.from(ex)
            )
        }

        is SitePlanCreationException.CourseFetchFailedException -> {
            logger.log(ex)
            call.respond(
                HttpStatusCode.InternalServerError,
                PlanExceptionResponse.from(ex)
            )
        }

        is SitePlanCreationException.VideoFetchFailedException -> {
            logger.log(ex)
            call.respond(
                HttpStatusCode.InternalServerError,
                PlanExceptionResponse.from(ex)
            )
        }

        is PlanNotFoundException -> {
            logger.log(ex)
            call.respond(
                HttpStatusCode.NotFound,
                PlanExceptionResponse.from(ex)
            )
        }

        else -> throw ex
    }
}
