package com.github.jasonskd.infrastructure.session

import util.logger.CustomException
import util.logger.LogLevel

sealed class SessionRunningException(override val message: String, cause: Throwable? = null) :
    CustomException(message, cause) {

    data class CreatingNewPageException(override val message: String = "Failed to create a new page for session") :
        SessionRunningException(message) {
        override val logLevel: LogLevel = LogLevel.ERROR
        override val displayName: String
            get() = "创建新会话页面失败🆕"
    }
}