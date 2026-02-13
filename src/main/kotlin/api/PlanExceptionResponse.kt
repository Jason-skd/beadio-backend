package api

import domain.InvalidStateException
import io.ktor.http.*
import kotlinx.serialization.Serializable
import service.plan.PlanCreationException
import service.plan.PlanNotFoundException
import service.plan.SitePlanCreationException
import util.sessionsCheck.SessionsNotReadyException

@Serializable
data class PlanExceptionResponse(
    override val message: String,
    override val exceptionType: PlanExceptionType,
    override val data: List<String>? = null
) : ExceptionResponse<List<String>> {

    companion object {
        fun resolve(ex: Throwable): Pair<HttpStatusCode, PlanExceptionResponse>? = when (ex) {
            is PlanCreationException -> statusFor(ex) to from(ex)
            is SitePlanCreationException -> HttpStatusCode.BadRequest to from(ex)
            is InvalidStateException -> HttpStatusCode.Conflict to from(ex)
            is SessionsNotReadyException -> HttpStatusCode.Conflict to from(ex)
            is PlanNotFoundException -> HttpStatusCode.NotFound to from(ex)
            else -> null
        }

        private fun statusFor(ex: PlanCreationException): HttpStatusCode = when (ex) {
            is PlanCreationException.ManagerAlreadyExistsException -> HttpStatusCode.Conflict
            is PlanCreationException.ManagerNotFoundException -> HttpStatusCode.NotFound
            is PlanCreationException.PlanSaveFailedException -> HttpStatusCode.InternalServerError
        }

        private fun from(ex: PlanCreationException): PlanExceptionResponse {
            return when (ex) {
                is PlanCreationException.ManagerAlreadyExistsException -> PlanExceptionResponse(
                    message = ex.displayName,
                    exceptionType = PlanExceptionType.MANAGER_ALREADY_EXISTS
                )

                is PlanCreationException.ManagerNotFoundException -> PlanExceptionResponse(
                    message = ex.displayName,
                    exceptionType = PlanExceptionType.MANAGER_NOT_FOUND
                )

                is PlanCreationException.PlanSaveFailedException -> PlanExceptionResponse(
                    message = ex.displayName,
                    exceptionType = PlanExceptionType.PLAN_SAVE_FAILED
                )
            }
        }

        private fun from(ex: SitePlanCreationException) = PlanExceptionResponse(
            message = ex.displayName,
            exceptionType = when (ex) {
                is SitePlanCreationException.IndexOutOfBoundsException -> PlanExceptionType.INDEX_OUT_OF_BOUNDS
            }
        )

        private fun from(ex: InvalidStateException) = PlanExceptionResponse(
            message = ex.displayName,
            exceptionType = PlanExceptionType.INVALID_STATE
        )

        private fun from(ex: PlanNotFoundException) = PlanExceptionResponse(
            message = ex.displayName,
            exceptionType = PlanExceptionType.PLAN_NOT_FOUND
        )

        private fun from(ex: SessionsNotReadyException) = PlanExceptionResponse(
            message = ex.displayName,
            exceptionType = PlanExceptionType.SESSIONS_NOT_READY,
            data = ex.notReadySites.map { it.name }
        )
    }
}
