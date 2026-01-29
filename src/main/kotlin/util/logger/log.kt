package util.logger

import mu.KLogger

fun KLogger.log(e: CustomException) {
    when (e.logLevel) {
        LogLevel.DEBUG -> debug { e.message }
        LogLevel.INFO -> info { e.message }
        LogLevel.WARN -> warn { e.message }
        LogLevel.ERROR -> error(e) { e.message }
    }
}