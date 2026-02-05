package com.github.jasonskd.api

import domain.InvalidStateException
import kotlinx.serialization.Serializable
import service.plan.PlanCreationException

@Serializable
data class PlanExceptionResponse(
    override val message: String,
    override val exceptionType: PlanExceptionType
) : ExceptionResponse<Unit> {
    override val data: Unit? get() = null

    companion object {
        fun from(ex: PlanCreationException): PlanExceptionResponse {
            return PlanExceptionResponse(
                message = ex.displayName,
                exceptionType = when (ex) {
                    is PlanCreationException.ManagerAlreadyExistsException -> PlanExceptionType.MANAGER_ALREADY_EXISTS
                    is PlanCreationException.ManagerNotFoundException -> PlanExceptionType.MANAGER_NOT_FOUND
                    is PlanCreationException.SessionsNotReadyException -> PlanExceptionType.SESSIONS_NOT_READY
                    is PlanCreationException.IndexOutOfBoundsException -> PlanExceptionType.INDEX_OUT_OF_BOUNDS
                    is PlanCreationException.PlanSaveFailedException -> PlanExceptionType.PLAN_SAVE_FAILED
                    is PlanCreationException.SiteFetchFailedException -> PlanExceptionType.SITE_FETCH_FAILED
                }
            )
        }

        fun from(ex: InvalidStateException): PlanExceptionResponse {
            return PlanExceptionResponse(
                message = ex.displayName,
                exceptionType = PlanExceptionType.INVALID_STATE
            )
        }
    }
}
