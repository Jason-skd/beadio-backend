package domain

import kotlinx.serialization.Serializable

@Serializable
data class Course(
    val name: String,
    val url: String,
    val videos: Map<String, Video> = emptyMap()
)