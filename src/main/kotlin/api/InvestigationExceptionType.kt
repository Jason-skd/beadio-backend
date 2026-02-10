package api

enum class InvestigationExceptionType : ExceptionType {
    // Factory layer
    ALL_VIDEOS_COLLECTED,
    MANAGER_ALREADY_EXISTS,
    MANAGER_NOT_FOUND,
    PLAN_SAVE_FAILED,

    // Cross-layer
    INVALID_STATE,
    SESSIONS_NOT_READY,
    PLAN_NOT_FOUND
}
