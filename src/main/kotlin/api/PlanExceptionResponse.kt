package api

import domain.InvalidStateException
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
        fun from(ex: PlanCreationException): PlanExceptionResponse {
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

        fun from(ex: SitePlanCreationException): PlanExceptionResponse {
            return PlanExceptionResponse(
                message = ex.displayName,
                exceptionType = when (ex) {
                    is SitePlanCreationException.IndexOutOfBoundsException -> PlanExceptionType.INDEX_OUT_OF_BOUNDS
                    is SitePlanCreationException.CourseFetchFailedException -> PlanExceptionType.COURSE_FETCH_FAILED
                    is SitePlanCreationException.VideoFetchFailedException -> PlanExceptionType.VIDEO_FETCH_FAILED
                }
            )
        }

        fun from(ex: InvalidStateException): PlanExceptionResponse {
            return PlanExceptionResponse(
                message = ex.displayName,
                exceptionType = PlanExceptionType.INVALID_STATE
            )
        }

        fun from(ex: PlanNotFoundException): PlanExceptionResponse {
            return PlanExceptionResponse(
                message = ex.displayName,
                exceptionType = PlanExceptionType.PLAN_NOT_FOUND
            )
        }

        fun from(ex: SessionsNotReadyException): PlanExceptionResponse {
            return PlanExceptionResponse(
                message = ex.displayName,
                exceptionType = PlanExceptionType.SESSIONS_NOT_READY,
                data = ex.notReadySites.map { it.name }
            )
        }
    }
}
