package domain

import kotlinx.serialization.Serializable

@Serializable
data class Plan(
    val name: String,
    val sites: Map<SupportedSite, Map<String, Course>> = emptyMap()
)