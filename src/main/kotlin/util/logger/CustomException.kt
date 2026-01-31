package util.logger

abstract class CustomException(override val message: String, override val cause: Throwable? = null) :
    RuntimeException(message, cause) {
    abstract val logLevel: LogLevel
    open val displayName: String = message
}