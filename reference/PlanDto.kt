package com.github.jason_skd.api.dto

import kotlinx.serialization.Serializable

sealed class PlanDto {
    abstract val planName: String
    abstract val message: String

    @Serializable
    data class ProcessResponse(
        override val planName: String,
        override val message: String
    ) : PlanDto()

    @Serializable
    data class FinishFetchingCourseResponse(
        override val planName: String,
        override val message: String
    ) : PlanDto()

    @Serializable
    data class FinishFetchingVideoResponse(
        override val planName: String,
        override val message: String
    ) : PlanDto()

    @Serializable
    data class FinishSavingPlanResponse(
        override val planName: String,
        override val message: String
    ) : PlanDto()

    @Serializable
    data class FinishInvestigatingVideoResponse(
        override val planName: String,
        override val message: String
    ) : PlanDto()

    @Serializable
    data class FailedResponse(
        override val planName: String,
        override val message: String
    ) : PlanDto()
}