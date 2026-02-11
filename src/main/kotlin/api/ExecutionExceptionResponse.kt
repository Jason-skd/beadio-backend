package api

import domain.InvalidStateException
import kotlinx.serialization.Serializable
import service.execution.ExecutionException
import service.plan.PlanNotFoundException
import util.sessionsCheck.SessionsNotReadyException

@Serializable
data class ExecutionExceptionResponse(
    override val message: String,
    override val exceptionType: ExecutionExceptionType,
    override val data: List<String>? = null
) : ExceptionResponse<List<String>> {

    companion object {
        fun from(exception: ExecutionException): ExecutionExceptionResponse {
            return when (exception) {
                is ExecutionException.AllVideosFinishedException -> ExecutionExceptionResponse(
                    message = exception.displayName,
                    exceptionType = ExecutionExceptionType.ALL_VIDEOS_FINISHED
                )

                is ExecutionException.ManagerAlreadyExistsException -> ExecutionExceptionResponse(
                    message = exception.displayName,
                    exceptionType = ExecutionExceptionType.MANAGER_ALREADY_EXISTS
                )

                is ExecutionException.ManagerNotFoundException -> ExecutionExceptionResponse(
                    message = exception.displayName,
                    exceptionType = ExecutionExceptionType.MANAGER_NOT_FOUND
                )

                is ExecutionException.PlanSaveFailedException -> ExecutionExceptionResponse(
                    message = exception.displayName,
                    exceptionType = ExecutionExceptionType.PLAN_SAVE_FAILED
                )

                is ExecutionException.SiteExecutionFailedException -> ExecutionExceptionResponse(
                    message = exception.displayName,
                    exceptionType = ExecutionExceptionType.SITE_EXECUTION_FAILED,
                    data = listOf(exception.siteName)
                )
            }
        }

        fun from(exception: InvalidStateException): ExecutionExceptionResponse {
            return ExecutionExceptionResponse(
                message = exception.displayName,
                exceptionType = ExecutionExceptionType.INVALID_STATE
            )
        }

        fun from(exception: SessionsNotReadyException): ExecutionExceptionResponse {
            return ExecutionExceptionResponse(
                message = exception.displayName,
                exceptionType = ExecutionExceptionType.SESSIONS_NOT_READY,
                data = exception.notReadySites.map { it.name }
            )
        }

        fun from(exception: PlanNotFoundException): ExecutionExceptionResponse {
            return ExecutionExceptionResponse(
                message = exception.displayName,
                exceptionType = ExecutionExceptionType.PLAN_NOT_FOUND
            )
        }
    }
}
