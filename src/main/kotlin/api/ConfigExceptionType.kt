package api

import kotlinx.serialization.Serializable

@Serializable
enum class ConfigExceptionType : ExceptionType {
    INVALID_BROWSER_CHANNEL,
    CONFIG_SAVE_FAILED,
    CONFIG_NOT_FOUND
}
