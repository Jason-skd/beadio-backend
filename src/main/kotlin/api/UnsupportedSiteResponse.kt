package com.github.jasonskd.api

import kotlinx.serialization.Serializable

@Serializable
data class UnsupportedSiteResponse(
    override val message: String,
    override val exceptionType: UnsupportedSiteExceptionType
) : ExceptionResponse<Unit> {
    override val data: Unit? get() = null

    companion object {
        fun from(ex: UnsupportedSiteException): UnsupportedSiteResponse {
            return UnsupportedSiteResponse(
                message = ex.displayName,
                exceptionType = when (ex) {
                    is UnsupportedSiteException.UnsupportedSiteException ->
                        UnsupportedSiteExceptionType.UNSUPPORTED_SITE
                }
            )
        }
    }
}
