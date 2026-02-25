package api

import api.ConfigExceptionType.CONFIG_NOT_FOUND
import api.ConfigExceptionType.CONFIG_SAVE_FAILED
import api.ConfigExceptionType.INVALID_BROWSER_CHANNEL
import io.ktor.http.*
import kotlinx.serialization.Serializable
import service.config.ConfigException

@Serializable
data class ConfigExceptionResponse(
    override val message: String,
    override val exceptionType: ConfigExceptionType,
    override val data: Unit? = null
) : ExceptionResponse<Unit> {
    companion object {
        fun resolve(ex: Throwable): Pair<HttpStatusCode, ConfigExceptionResponse>? = when (ex) {
            is ConfigException.InvalidBrowserChannelException ->
                HttpStatusCode.BadRequest to ConfigExceptionResponse(ex.displayName, INVALID_BROWSER_CHANNEL)
            is ConfigException.ConfigSaveFailedException ->
                HttpStatusCode.InternalServerError to ConfigExceptionResponse(ex.displayName, CONFIG_SAVE_FAILED)
            is ConfigException.ConfigNotFoundException ->
                HttpStatusCode.NotFound to ConfigExceptionResponse(ex.displayName, CONFIG_NOT_FOUND)
            else -> null
        }
    }
}
