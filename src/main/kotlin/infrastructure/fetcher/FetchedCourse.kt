package infrastructure.fetcher

import kotlinx.serialization.Serializable

@Serializable
data class FetchedCourse(val name: String, val url: String)
