package api.routes

import api.BreakGeneralResponse
import io.ktor.http.*
import io.ktor.server.application.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import kotlinx.coroutines.runBlocking
import mu.KotlinLogging
import service.execution.ExecuteManagerFactory
import service.investigation.InvestigateManagerFactory
import service.plan.PlanCreationManagerFactory
import service.session.SessionsManager

fun Route.breakRoutes(
    sessionsManager: SessionsManager,
    planCreationManagerFactory: PlanCreationManagerFactory,
    investigateManagerFactory: InvestigateManagerFactory,
    executeManagerFactory: ExecuteManagerFactory
) {
    val logger = KotlinLogging.logger {}

    post("/break") {
        logger.info { "收到关闭服务请求，开始释放资源..." }

        // 响应客户端 (move response BEFORE cleanup)
        call.respond(HttpStatusCode.OK, BreakGeneralResponse.success())

        // 使用 runBlocking 确保所有清理完成
        runBlocking {
            try {
                executeManagerFactory.close()
                logger.debug { "ExecuteManagerFactory 已关闭" }
            } catch (e: Exception) {
                logger.warn(e) { "关闭 ExecuteManagerFactory 时出错" }
            }

            try {
                investigateManagerFactory.close()
                logger.debug { "InvestigateManagerFactory 已关闭" }
            } catch (e: Exception) {
                logger.warn(e) { "关闭 InvestigateManagerFactory 时出错" }
            }

            try {
                planCreationManagerFactory.close()
                logger.debug { "PlanCreationManagerFactory 已关闭" }
            } catch (e: Exception) {
                logger.warn(e) { "关闭 PlanCreationManagerFactory 时出错" }
            }

            try {
                sessionsManager.close()
                logger.debug { "SessionsManager 已关闭" }
            } catch (e: Exception) {
                logger.warn(e) { "关闭 SessionsManager 时出错" }
            }
        }

        logger.info { "所有资源已释放，准备退出" }
        Runtime.getRuntime().halt(0)
    }
}
