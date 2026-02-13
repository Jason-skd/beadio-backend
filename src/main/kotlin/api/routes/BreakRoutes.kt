package api.routes

import api.BreakGeneralResponse
import io.ktor.http.*
import io.ktor.server.application.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import kotlinx.coroutines.delay
import mu.KotlinLogging
import service.execution.ExecuteManagerFactory
import service.investigation.InvestigateManagerFactory
import service.plan.PlanCreationManagerFactory
import service.session.SessionsManager
import kotlin.system.exitProcess

fun Route.breakRoutes(
    sessionsManager: SessionsManager,
    planCreationManagerFactory: PlanCreationManagerFactory,
    investigateManagerFactory: InvestigateManagerFactory,
    executeManagerFactory: ExecuteManagerFactory
) {
    val logger = KotlinLogging.logger {}

    post("/break") {
        logger.info { "收到关闭服务请求，开始释放资源..." }

        // 关闭所有 Manager 资源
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

        // 响应客户端
        call.respond(HttpStatusCode.OK, BreakGeneralResponse.success())

        // 延迟确保响应发送完成后再终止
        delay(100)

        // 关闭 Ktor 服务（触发 shutdown hooks 优雅关闭）
        exitProcess(0)
    }
}
