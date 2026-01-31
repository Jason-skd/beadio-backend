package com.github.jasonskd.api

import kotlinx.serialization.Serializable

@Serializable
enum class SessionRouteExceptionType : ExceptionType {
    UNSUPPORTED_SITE
}
