package domain

import kotlinx.serialization.Serializable

@Serializable
data class Config(
    val browserChannel: String,
    val lastPlanName: String? = null
)
