package api

import kotlinx.serialization.Serializable

/**
 * Request body for POST /plans/new
 */
@Serializable
data class CreatePlanRequest(val sites: List<String>)

/**
 * Request body for POST /plans/new/videos
 */
@Serializable
data class FetchVideosRequest(val selection: Map<String, List<Int>>)

/**
 * Request body for PUT /plans/new
 */
@Serializable
data class SavePlanRequest(val planName: String)

/**
 * Request body for DELETE /plans
 */
@Serializable
data class DeletePlanRequest(val planName: String)
