package api

enum class ExecutionExceptionType : ExceptionType {
    // Factory layer
    ALL_VIDEOS_FINISHED,
    MANAGER_ALREADY_EXISTS,
    MANAGER_NOT_FOUND,
    PLAN_SAVE_FAILED,
    SITE_EXECUTION_FAILED,

    // Cross-layer
    INVALID_STATE,
    SESSIONS_NOT_READY,
    PLAN_NOT_FOUND
}
