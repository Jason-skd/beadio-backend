package com.github.jasonskd.api

import kotlinx.serialization.Serializable

@Serializable
enum class UnsupportedSiteExceptionType : ExceptionType {
    UNSUPPORTED_SITE
}
