package com.github.jasonskd.api.routes

import com.github.jasonskd.api.CreatePlanRequest
import com.github.jasonskd.api.FetchVideosRequest
import com.github.jasonskd.api.PlanExceptionResponse
import com.github.jasonskd.api.PlanGeneralResponse
import com.github.jasonskd.api.SavePlanRequest
import com.github.jasonskd.api.UnsupportedSiteException
import com.github.jasonskd.api.UnsupportedSiteResponse
import domain.InvalidStateException
import domain.SupportedSite
import io.ktor.http.*
import io.ktor.server.application.*
import io.ktor.server.request.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import kotlinx.serialization.Serializable
import mu.KotlinLogging
import service.plan.PlanCreationException
import service.plan.PlanCreationManagerFactory
import service.plan.PlanCreationState
import util.logger.log

fun Route.planRoutes(factory: PlanCreationManagerFactory) {
    val logger = KotlinLogging.logger {}

    route("/plans/new") {

        // POST /plans/new - 创建 Manager
        post {
            val request = call.receive<CreatePlanRequest>()
            logger.info { "Creating plan creation manager for sites: ${request.sites}" }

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
                    logger.debug { "Plan creation manager created successfully" }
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
            logger.debug { "Getting plan creation state" }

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
            logger.info { "Triggering course fetch" }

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
            logger.info { "Triggering video fetch with selection: ${request.selection}" }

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
                    logger.debug { "Video fetch initiated" }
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
            logger.info { "Saving plan: ${request.planName}" }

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
                    logger.debug { "Plan saved successfully: ${request.planName}" }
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
            logger.info { "Closing plan creation manager" }
            factory.close()
            call.respond(HttpStatusCode.OK)
        }
    }
}

private suspend fun handlePlanException(logger: mu.KLogger, call: ApplicationCall, ex: Throwable) {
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

        is PlanCreationException.SessionsNotReadyException -> {
            logger.log(ex)
            call.respond(
                HttpStatusCode.Conflict,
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

        is PlanCreationException.IndexOutOfBoundsException -> {
            logger.log(ex)
            call.respond(
                HttpStatusCode.BadRequest,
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

        is PlanCreationException.SiteFetchFailedException -> {
            logger.log(ex)
            call.respond(
                HttpStatusCode.InternalServerError,
                PlanExceptionResponse.from(ex)
            )
        }

        else -> throw ex
    }
}
