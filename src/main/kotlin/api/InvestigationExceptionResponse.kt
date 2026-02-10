package api

import domain.InvalidStateException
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
        fun from(exception: InvestigationException): InvestigationExceptionResponse {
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

        fun from(exception: InvalidStateException): InvestigationExceptionResponse {
            return InvestigationExceptionResponse(
                message = exception.displayName,
                exceptionType = InvestigationExceptionType.INVALID_STATE
            )
        }

        fun from(exception: SessionsNotReadyException): InvestigationExceptionResponse {
            return InvestigationExceptionResponse(
                message = exception.displayName,
                exceptionType = InvestigationExceptionType.SESSIONS_NOT_READY,
                data = exception.notReadySites.map { it.name }
            )
        }

        fun from(exception: PlanNotFoundException): InvestigationExceptionResponse {
            return InvestigationExceptionResponse(
                message = exception.displayName,
                exceptionType = InvestigationExceptionType.PLAN_NOT_FOUND
            )
        }
    }
}
