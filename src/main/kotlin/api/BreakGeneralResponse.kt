package api

import kotlinx.serialization.Serializable

@Serializable
sealed class BreakGeneralResponse : GeneralResponse<Unit> {
    override val data: Unit? = null

    @Serializable
    data class Success(override val message: String) : BreakGeneralResponse()

    companion object {
        fun success(message: String = "服务已关闭") = Success(message)
    }
}
