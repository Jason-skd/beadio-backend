package api

import domain.InvalidStateException
import io.ktor.http.*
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
        fun resolve(ex: Throwable): Pair<HttpStatusCode, ExecutionExceptionResponse>? = when (ex) {
            is ExecutionException -> statusFor(ex) to from(ex)
            is InvalidStateException -> HttpStatusCode.Conflict to from(ex)
            is SessionsNotReadyException -> HttpStatusCode.Conflict to from(ex)
            is PlanNotFoundException -> HttpStatusCode.NotFound to from(ex)
            else -> null
        }

        private fun statusFor(ex: ExecutionException): HttpStatusCode = when (ex) {
            is ExecutionException.AllVideosFinishedException -> HttpStatusCode.Conflict
            is ExecutionException.ManagerAlreadyExistsException -> HttpStatusCode.Conflict
            is ExecutionException.ManagerNotFoundException -> HttpStatusCode.NotFound
            is ExecutionException.PlanSaveFailedException -> HttpStatusCode.InternalServerError
        }

        private fun from(exception: ExecutionException): ExecutionExceptionResponse {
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
            }
        }

        private fun from(exception: InvalidStateException) = ExecutionExceptionResponse(
            message = exception.displayName,
            exceptionType = ExecutionExceptionType.INVALID_STATE
        )

        private fun from(exception: SessionsNotReadyException) = ExecutionExceptionResponse(
            message = exception.displayName,
            exceptionType = ExecutionExceptionType.SESSIONS_NOT_READY,
            data = exception.notReadySites.map { it.name }
        )

        private fun from(exception: PlanNotFoundException) = ExecutionExceptionResponse(
            message = exception.displayName,
            exceptionType = ExecutionExceptionType.PLAN_NOT_FOUND
        )
    }
}
