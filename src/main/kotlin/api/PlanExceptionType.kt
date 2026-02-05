package com.github.jasonskd.api

import kotlinx.serialization.Serializable

@Serializable
enum class PlanExceptionType : ExceptionType {
    MANAGER_ALREADY_EXISTS,
    MANAGER_NOT_FOUND,
    SESSIONS_NOT_READY,
    INVALID_STATE,
    INDEX_OUT_OF_BOUNDS,
    PLAN_SAVE_FAILED,
    SITE_FETCH_FAILED
}
