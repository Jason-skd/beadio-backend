package api

import kotlinx.serialization.Serializable
import service.execution.ExecutionState
import service.execution.SiteExecutionState

@Serializable
data class ExecutionProgressData(
    val planProgress: ProgressPair,
    val sites: Map<String, SiteProgressData>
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
    @Serializable
    data class Processing(override val message: String, override val data: ExecutionProgressData? = null) :
        ExecutionGeneralResponse()

    @Serializable
    data class Ready(override val message: String, override val data: ExecutionProgressData? = null) :
        ExecutionGeneralResponse()

    @Serializable
    data class Failed(override val message: String, override val data: ExecutionProgressData? = null) :
        ExecutionGeneralResponse()

    companion object {
        fun from(state: ExecutionState): ExecutionGeneralResponse {
            return when (state) {
                is ExecutionState.Idle -> Processing("空闲")
                is ExecutionState.Executing -> {
                    val progressMessages = state.siteStates.map { (siteName, siteState) ->
                        formatSiteProgress(siteName, siteState)
                    }
                    val message = "正在执行播放任务: ${progressMessages.joinToString("; ")}"

                    val sitesData = mutableMapOf<String, SiteProgressData>()
                    for ((siteName, siteState) in state.siteStates) {
                        when (siteState) {
                            is SiteExecutionState.Executing -> {
                                sitesData[siteName] = SiteProgressData(
                                    siteProgress = ProgressPair(siteState.siteWatched, siteState.siteDuration),
                                    currentVideo = VideoProgressData(
                                        name = siteState.currentVideoName,
                                        watched = siteState.currentVideoWatched,
                                        duration = siteState.currentVideoDuration
                                    )
                                )
                            }
                            is SiteExecutionState.Completed -> {
                                sitesData[siteName] = SiteProgressData(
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
                is ExecutionState.Completed -> Ready("播放完成")
                is ExecutionState.Failed -> Failed(state.displayName)
            }
        }

        private fun formatSiteProgress(siteName: String, state: SiteExecutionState): String {
            return when (state) {
                is SiteExecutionState.Idle -> "$siteName: 空闲"
                is SiteExecutionState.Executing -> "$siteName: ${state.currentVideoName} (${state.completed}/${state.total})"
                is SiteExecutionState.Completed -> "$siteName: 完成 (${state.total})"
                is SiteExecutionState.Failed -> "$siteName: 失败"
            }
        }
    }
}
