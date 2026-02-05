package com.github.jasonskd.api

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.encodeToJsonElement
import service.plan.PlanCreationState

private val json = kotlinx.serialization.json.Json

@Serializable
sealed class PlanGeneralResponse : GeneralResponse<JsonElement?> {

    @Serializable
    data class Ready(
        override val message: String,
        override val data: JsonElement?
    ) : PlanGeneralResponse()

    @Serializable
    data class Processing(override val message: String) : PlanGeneralResponse() {
        override val data: JsonElement? = null
    }

    @Serializable
    data class Failed(override val message: String) : PlanGeneralResponse() {
        override val data: JsonElement? = null
    }

    companion object {
        fun from(state: PlanCreationState): PlanGeneralResponse = when (state) {
            is PlanCreationState.Idle -> Processing(state.displayName)
            is PlanCreationState.FetchingCourses -> Processing(state.displayName)
            is PlanCreationState.AwaitingCourseSelection -> Ready(
                state.displayName,
                json.encodeToJsonElement(state.courses)
            )

            is PlanCreationState.FetchingVideos -> Processing(state.displayName)
            is PlanCreationState.AwaitingPlanSave -> Processing(state.displayName)
            is PlanCreationState.Completed -> Ready(
                state.displayName,
                json.encodeToJsonElement(state.planName)
            )

            is PlanCreationState.Failed -> Failed(state.displayName)
        }
    }
}
