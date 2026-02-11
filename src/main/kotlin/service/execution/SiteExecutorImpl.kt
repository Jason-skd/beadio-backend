package service.execution

import domain.Course
import infrastructure.investigator.VideoInvestigator
import infrastructure.player.VideoPlayer
import infrastructure.session.SessionHost
import kotlinx.coroutines.*
import mu.KLogger
import mu.KotlinLogging
import util.state.AbstractStateMachine

/**
 * SiteExecutor 实现
 * 对单个网站的所有未完成视频进行顺序播放
 *
 * 在 sessionHost.dispatcher 上顺序执行，每个视频播放后每 2 秒轮询检查 finished 状态
 */
class SiteExecutorImpl(
    private val sessionHost: SessionHost,
    private val videoPlayer: VideoPlayer,
    private val videoInvestigator: VideoInvestigator,
    private val courses: Map<String, Course>
) : SiteExecutor, AbstractStateMachine<SiteExecutionState>(SiteExecutionState.Idle) {

    companion object {
        const val POLL_INTERVAL_MS = 2000L
    }

    override val logger: KLogger = KotlinLogging.logger {}

    private val allVideos = courses.values.flatMap { it.videos.values }
    private val siteTotalDuration: Int = allVideos.sumOf { it.duration ?: 0 }
    private val baseFinishedWatched: Int = allVideos.filter { it.finished }.sumOf { it.watched ?: 0 }

    private val scope = CoroutineScope(sessionHost.dispatcher + SupervisorJob())

    override fun start(): Result<Unit> {
        requireState<SiteExecutionState.Idle>().getOrElse { return Result.failure(it) }

        val videoEntries = courses.flatMap { (courseName, course) ->
            course.videos.filter { (_, video) -> !video.finished }
                .map { (videoName, video) -> Triple(courseName, videoName, video) }
        }

        val total = videoEntries.size
        var completed = 0
        var accumulatedWatched = 0

        scope.launch {
            try {
                for ((courseName, videoName, video) in videoEntries) {
                    val page = getOrTransitionFailed(sessionHost.newPage(video.url)) { error ->
                        SiteExecutionState.Failed(displayName = "创建页面失败", exception = error)
                    } ?: return@launch

                    page.use { page ->
                        // Play the video
                        getOrTransitionFailed(videoPlayer.playVideo(page)) {
                            SiteExecutionException.VideoPlaybackFailedException(videoName, it).toFailed()
                        } ?: return@launch

                        // Poll until finished
                        var finished = false
                        var currentVideoWatched = 0
                        var currentVideoDuration = 0

                        while (!finished) {
                            delay(POLL_INTERVAL_MS)

                            val videoData = getOrTransitionFailed(videoInvestigator.investigate(page, videoName)) {
                                SiteExecutionException.VideoInvestigationFailedException(videoName, it).toFailed()
                            } ?: return@launch

                            finished = videoData.finished
                            currentVideoWatched = videoData.watched
                            currentVideoDuration = videoData.duration

                            transitionTo(
                                SiteExecutionState.Executing(
                                    currentVideoName = videoName,
                                    currentVideoWatched = currentVideoWatched,
                                    currentVideoDuration = currentVideoDuration,
                                    completed = completed,
                                    total = total,
                                    siteWatched = baseFinishedWatched + accumulatedWatched + currentVideoWatched,
                                    siteDuration = siteTotalDuration
                                )
                            )
                        }

                        accumulatedWatched += currentVideoWatched
                        completed++
                    }
                }

                transitionTo(SiteExecutionState.Completed(
                    total = total,
                    siteWatched = baseFinishedWatched + accumulatedWatched,
                    siteDuration = siteTotalDuration
                ))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                transitionTo(
                    SiteExecutionState.Failed(
                        displayName = e.message ?: "未知错误",
                        exception = e
                    )
                )
            }
        }

        return Result.success(Unit)
    }

    override suspend fun cleanup() {
        scope.cancel()
        scope.coroutineContext[Job]?.join()
    }

    private fun SiteExecutionException.toFailed() = SiteExecutionState.Failed(displayName, this)
}
