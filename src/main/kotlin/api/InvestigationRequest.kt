package api

import kotlinx.serialization.Serializable

@Serializable
data class CreateInvestigationRequest(val planName: String)
