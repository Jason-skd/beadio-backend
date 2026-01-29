package com.github.jason_skd.util.logger

abstract class CustomException(override val message: String, override val cause: Throwable? = null) :
    RuntimeException(message, cause) {
    abstract val logLevel: LogLevel
}