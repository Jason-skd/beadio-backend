package com.github.jasonskd.api

import kotlinx.serialization.Serializable

@Serializable
data class SessionRouteExceptionResponse(
    override val message: String,
    override val exceptionType: SessionRouteExceptionType
) : ExceptionResponse<Unit> {
    override val data: Unit? get() = null

    companion object {
        fun from(ex: SessionRouteException): SessionRouteExceptionResponse {
            return SessionRouteExceptionResponse(
                message = ex.displayName,
                exceptionType = when (ex) {
                    is SessionRouteException.UnsupportedSiteException ->
                        SessionRouteExceptionType.UNSUPPORTED_SITE
                }
            )
        }
    }
}
