package api.routes

import io.ktor.http.*
import io.ktor.server.application.*
import io.ktor.server.response.*
import mu.KLogger
import util.logger.CustomException
import util.logger.log

// 通用异常处理: log + respond
internal suspend inline fun <reified R : Any> handleException(
    logger: KLogger,
    call: ApplicationCall,
    ex: Throwable,
    resolve: (Throwable) -> Pair<HttpStatusCode, R>?
) {
    val (statusCode, response) = resolve(ex) ?: throw ex
    (ex as? CustomException)?.let { logger.log(it) }
    call.respond(statusCode, response)
}
