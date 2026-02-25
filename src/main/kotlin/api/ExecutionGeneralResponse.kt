package api

import domain.SupportedSite
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import service.execution.ExecutionState
import service.execution.SiteExecutionState

@Serializable
data class ExecutionProgressData(
    val planProgress: ProgressPair,
    val sites: Map<SupportedSite, SiteProgressData>
)

@Serializable
data class SiteProgressData(
    val siteProgress: ProgressPair,
    val currentVideo: VideoProgressData?
)

@Serializable
data class VideoProgressData(
    val name: String,
    val watched: Int,
    val duration: Int
)

@Serializable
data class ProgressPair(
    val watched: Int,
    val duration: Int
)

@Serializable
sealed class ExecutionGeneralResponse : GeneralResponse<ExecutionProgressData> {
    @Serializable @SerialName("Processing")
    data class Processing(override val message: String, override val data: ExecutionProgressData? = null) :
        ExecutionGeneralResponse()

    @Serializable @SerialName("Ready")
    data class Ready(override val message: String, override val data: ExecutionProgressData? = null) :
        ExecutionGeneralResponse()

    @Serializable @SerialName("Failed")
    data class Failed(override val message: String, override val data: ExecutionProgressData? = null) :
        ExecutionGeneralResponse()

    companion object {
        fun from(state: ExecutionState): ExecutionGeneralResponse {
            return when (state) {
                is ExecutionState.Idle -> Processing(state.displayName)
                is ExecutionState.Executing -> {
                    val progressMessages = state.siteStates.map { (site, siteState) ->
                        "${site.name}: ${siteState.displayName}"
                    }
                    val message = "${state.displayName}: ${progressMessages.joinToString("; ")}"

                    val sitesData = mutableMapOf<SupportedSite, SiteProgressData>()
                    for ((site, siteState) in state.siteStates) {
                        when (siteState) {
                            is SiteExecutionState.Executing -> {
                                sitesData[site] = SiteProgressData(
                                    siteProgress = ProgressPair(siteState.siteWatched, siteState.siteDuration),
                                    currentVideo = VideoProgressData(
                                        name = siteState.currentVideoName,
                                        watched = siteState.currentVideoWatched,
                                        duration = siteState.currentVideoDuration
                                    )
                                )
                            }

                            is SiteExecutionState.Completed -> {
                                sitesData[site] = SiteProgressData(
                                    siteProgress = ProgressPair(siteState.siteWatched, siteState.siteDuration),
                                    currentVideo = null
                                )
                            }

                            else -> {}
                        }
                    }

                    val planWatched = sitesData.values.sumOf { it.siteProgress.watched }
                    val planDuration = sitesData.values.sumOf { it.siteProgress.duration }

                    val data = if (sitesData.isNotEmpty()) {
                        ExecutionProgressData(
                            planProgress = ProgressPair(planWatched, planDuration),
                            sites = sitesData
                        )
                    } else null

                    Processing(message, data)
                }

                is ExecutionState.Completed -> Ready(state.displayName)
                is ExecutionState.Failed -> Failed(state.displayName)
            }
        }
    }
}
