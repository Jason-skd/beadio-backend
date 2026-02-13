package api.routes

import api.*
import domain.SupportedSite
import io.ktor.http.*
import io.ktor.server.request.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import mu.KLogger
import mu.KotlinLogging
import service.plan.PlanCreationManagerFactory
import service.plan.PlansManager
import util.logger.CustomException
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

            val manager = factory.create(sites).getOrElse {
                return@post handlePlanException(logger, call, it)
            }
            call.respond(HttpStatusCode.OK, PlanGeneralResponse.from(manager.state.value))
        }

        // GET /plans/new - 获取状态
        get {
            val state = factory.getState().getOrElse {
                return@get handlePlanException(logger, call, it)
            }
            call.respond(HttpStatusCode.OK, PlanGeneralResponse.from(state))
        }

        // POST /plans/new/courses - 收集课程
        post("/courses") {
            val manager = factory.getManager().getOrElse {
                return@post handlePlanException(logger, call, it)
            }

            manager.fetchAllCourses().getOrElse {
                return@post handlePlanException(logger, call, it)
            }
            call.respond(HttpStatusCode.OK, PlanGeneralResponse.from(manager.state.value))
        }

        // POST /plans/new/videos - 收集视频
        post("/videos") {
            val request = call.receive<FetchVideosRequest>()

            val manager = factory.getManager().getOrElse {
                return@post handlePlanException(logger, call, it)
            }

            // 将 String key 转换为 SupportedSite
            val selection = mutableMapOf<SupportedSite, List<Int>>()
            for ((siteName, indices) in request.selection) {
                val site = SupportedSite.fromName(siteName)
                if (site == null) {
                    handlePlanException(logger, call, UnsupportedSiteException.UnsupportedSiteException(siteName))
                    return@post
                }
                selection[site] = indices
            }

            manager.fetchVideos(selection).getOrElse {
                return@post handlePlanException(logger, call, it)
            }
            call.respond(HttpStatusCode.OK, PlanGeneralResponse.from(manager.state.value))
        }

        // PUT /plans/new - 保存计划
        put {
            val request = call.receive<SavePlanRequest>()

            val manager = factory.getManager().getOrElse {
                return@put handlePlanException(logger, call, it)
            }

            manager.savePlan(request.planName).getOrElse {
                return@put handlePlanException(logger, call, it)
            }
            call.respond(HttpStatusCode.OK, PlanGeneralResponse.from(manager.state.value))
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

            plansManager.deletePlan(request.planName).getOrElse {
                return@delete handlePlanException(logger, call, it)
            }
            call.respond(HttpStatusCode.OK)
        }
    }
}

private suspend fun handlePlanException(logger: KLogger, call: RoutingCall, ex: Throwable) {
    // UnsupportedSiteException 使用独立的 Response 类型
    if (ex is UnsupportedSiteException) {
        logger.log(ex)
        call.respond(HttpStatusCode.BadRequest, UnsupportedSiteResponse.from(ex))
        return
    }

    val (statusCode, response) = PlanExceptionResponse.resolve(ex) ?: throw ex
    (ex as? CustomException)?.let { logger.log(it) }
    call.respond(statusCode, response)
}
