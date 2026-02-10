package api

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import service.investigation.InvestigationState

@Serializable
sealed class InvestigationGeneralResponse : GeneralResponse<JsonElement> {
    @Serializable
    data class Processing(override val message: String) : InvestigationGeneralResponse() {
        override val data: JsonElement? = null
    }

    @Serializable
    data class Ready(override val message: String) : InvestigationGeneralResponse() {
        override val data: JsonElement? = null
    }

    @Serializable
    data class Failed(override val message: String, override val data: JsonElement? = null) :
        InvestigationGeneralResponse() {
    }

    companion object {
        fun from(state: InvestigationState): InvestigationGeneralResponse {
            return when (state) {
                is InvestigationState.Idle -> Processing("空闲")
                is InvestigationState.Investigating -> Processing("正在收集视频信息 (${state.completed}/${state.total})")
                is InvestigationState.Completed -> Ready("收集完成")
                is InvestigationState.Failed -> Failed(state.displayName)
            }
        }
    }
}
