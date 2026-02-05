package com.github.jasonskd.api

import util.logger.CustomException
import util.logger.LogLevel

sealed class UnsupportedSiteException(
    message: String,
    override val displayName: String,
    override val logLevel: LogLevel
) : CustomException(message) {

    data class UnsupportedSiteException(val siteName: String) : com.github.jasonskd.api.UnsupportedSiteException(
        message = "Unsupported site: $siteName",
        displayName = "不支持的网站: $siteName",
        logLevel = LogLevel.DEBUG
    )
}
