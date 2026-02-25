package service.config

import util.logger.CustomException
import util.logger.LogLevel

sealed class ConfigException(message: String, cause: Throwable? = null) : CustomException(message, cause) {
    class InvalidBrowserChannelException(val channel: String) : ConfigException(
        message = "Browser channel not installed: $channel"
    ) {
        override val logLevel = LogLevel.WARN
        override val displayName = "浏览器渠道未安装: $channel"
    }

    class ConfigSaveFailedException(cause: Throwable) : ConfigException(
        message = "Failed to save config", cause = cause
    ) {
        override val logLevel = LogLevel.WARN
        override val displayName = "保存配置失败"
    }

    class ConfigNotFoundException : ConfigException(message = "Config not found") {
        override val logLevel = LogLevel.DEBUG
        override val displayName = "配置不存在"
    }
}
