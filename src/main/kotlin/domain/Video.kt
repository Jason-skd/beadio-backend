package domain

import kotlinx.serialization.Serializable

@Serializable
data class Video(
    val name: String,
    val url: String,
    val finished: Boolean = false,
    val duration: Int? = null,
    val watched: Int? = null
)