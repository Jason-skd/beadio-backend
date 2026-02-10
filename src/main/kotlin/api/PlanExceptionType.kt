package api

import kotlinx.serialization.Serializable

@Serializable
enum class PlanExceptionType : ExceptionType {
    // PlanCreationException (Factory/Manager 层)
    MANAGER_ALREADY_EXISTS,
    MANAGER_NOT_FOUND,
    SESSIONS_NOT_READY,
    PLAN_SAVE_FAILED,

    // SitePlanCreationException (Creator 层穿透)
    INDEX_OUT_OF_BOUNDS,
    COURSE_FETCH_FAILED,
    VIDEO_FETCH_FAILED,

    // InvalidStateException
    INVALID_STATE,

    // PlansManager 层
    PLAN_NOT_FOUND
}
