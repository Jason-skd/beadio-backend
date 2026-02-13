package api

import domain.InvalidStateException
import io.ktor.http.*
import kotlinx.serialization.Serializable
import service.investigation.InvestigationException
import service.plan.PlanNotFoundException
import util.sessionsCheck.SessionsNotReadyException

@Serializable
data class InvestigationExceptionResponse(
    override val message: String,
    override val exceptionType: InvestigationExceptionType,
    override val data: List<String>? = null
) : ExceptionResponse<List<String>> {

    companion object {
        fun resolve(ex: Throwable): Pair<HttpStatusCode, InvestigationExceptionResponse>? = when (ex) {
            is InvestigationException -> statusFor(ex) to from(ex)
            is InvalidStateException -> HttpStatusCode.Conflict to from(ex)
            is SessionsNotReadyException -> HttpStatusCode.Conflict to from(ex)
            is PlanNotFoundException -> HttpStatusCode.NotFound to from(ex)
            else -> null
        }

        private fun statusFor(ex: InvestigationException): HttpStatusCode = when (ex) {
            is InvestigationException.AllVideosCollectedException -> HttpStatusCode.Conflict
            is InvestigationException.ManagerAlreadyExistsException -> HttpStatusCode.Conflict
            is InvestigationException.ManagerNotFoundException -> HttpStatusCode.NotFound
            is InvestigationException.PlanSaveFailedException -> HttpStatusCode.InternalServerError
        }

        private fun from(exception: InvestigationException): InvestigationExceptionResponse {
            return when (exception) {
                is InvestigationException.AllVideosCollectedException -> InvestigationExceptionResponse(
                    message = exception.displayName,
                    exceptionType = InvestigationExceptionType.ALL_VIDEOS_COLLECTED
                )

                is InvestigationException.ManagerAlreadyExistsException -> InvestigationExceptionResponse(
                    message = exception.displayName,
                    exceptionType = InvestigationExceptionType.MANAGER_ALREADY_EXISTS
                )

                is InvestigationException.ManagerNotFoundException -> InvestigationExceptionResponse(
                    message = exception.displayName,
                    exceptionType = InvestigationExceptionType.MANAGER_NOT_FOUND
                )

                is InvestigationException.PlanSaveFailedException -> InvestigationExceptionResponse(
                    message = exception.displayName,
                    exceptionType = InvestigationExceptionType.PLAN_SAVE_FAILED
                )
            }
        }

        private fun from(exception: InvalidStateException) = InvestigationExceptionResponse(
            message = exception.displayName,
            exceptionType = InvestigationExceptionType.INVALID_STATE
        )

        private fun from(exception: SessionsNotReadyException) = InvestigationExceptionResponse(
            message = exception.displayName,
            exceptionType = InvestigationExceptionType.SESSIONS_NOT_READY,
            data = exception.notReadySites.map { it.name }
        )

        private fun from(exception: PlanNotFoundException) = InvestigationExceptionResponse(
            message = exception.displayName,
            exceptionType = InvestigationExceptionType.PLAN_NOT_FOUND
        )
    }
}
