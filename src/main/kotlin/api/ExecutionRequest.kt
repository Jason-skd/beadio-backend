package api

import kotlinx.serialization.Serializable

@Serializable
data class CreateExecutionRequest(val planName: String)
