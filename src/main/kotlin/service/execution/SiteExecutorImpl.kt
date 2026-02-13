package service.execution

import domain.Course
import infrastructure.investigator.VideoInvestigator
import infrastructure.player.VideoPlayer
import infrastructure.session.SessionHost
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import util.state.AbstractStateMachine

class SiteExecutorImpl(
    private val sessionHost: SessionHost,
    private val videoPlayer: VideoPlayer,
    private val videoInvestigator: VideoInvestigator,
    private val courses: Map<String, Course>
) : SiteExecutor, AbstractStateMachine<SiteExecutionState>(
    SiteExecutionState.Idle,
    dispatcher = sessionHost.dispatcher
) {

    companion object {
        const val POLL_INTERVAL_MS = 2000L
    }

    private val allVideos = courses.values.flatMap { it.videos.values }
    private val siteTotalDuration: Int = allVideos.sumOf { it.duration ?: 0 }
    private val baseFinishedWatched: Int = allVideos.filter { it.finished }.sumOf { it.watched ?: 0 }

    override fun start(): Result<Unit> {
        requireState<SiteExecutionState.Idle>().getOrElse { return Result.failure(it) }

        val videoEntries = courses.flatMap { (courseName, course) ->
            course.videos.filter { (_, video) -> !video.finished }
                .map { (videoName, video) -> Triple(courseName, videoName, video) }
        }

        executeAllVideos(videoEntries)

        return Result.success(Unit)
    }

    private fun executeAllVideos(videoEntries: List<Triple<String, String, domain.Video>>) {
        val total = videoEntries.size
        var completed = 0
        var accumulatedWatched = 0

        scope.launch {
            try {
                for ((courseName, videoName, video) in videoEntries) {
                    val videoWatched = executeVideo(videoName, video, completed, total, accumulatedWatched)
                        ?: return@launch

                    accumulatedWatched += videoWatched
                    completed++
                }

                transitionTo(
                    SiteExecutionState.Completed(
                        total = total,
                        siteWatched = baseFinishedWatched + accumulatedWatched,
                        siteDuration = siteTotalDuration
                    )
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                transitionTo(SiteExecutionState.Failed(exception = e))
            }
        }
    }

    private suspend fun executeVideo(
        videoName: String,
        video: domain.Video,
        completed: Int,
        total: Int,
        accumulatedWatched: Int
    ): Int? {
        val page = getOrTransitionFailed(sessionHost.newPage(video.url)) { error ->
            SiteExecutionState.Failed(exception = error)
        } ?: return null

        return page.use {
            playAndPollVideo(page, videoName, completed, total, accumulatedWatched)
        }
    }

    private suspend fun playAndPollVideo(
        page: com.microsoft.playwright.Page,
        videoName: String,
        completed: Int,
        total: Int,
        accumulatedWatched: Int
    ): Int? {
        getOrTransitionFailed(videoPlayer.playVideo(page)) {
            SiteExecutionState.Failed(exception = it)
        } ?: return null

        return pollVideoProgress(page, videoName, completed, total, accumulatedWatched)
    }

    private suspend fun pollVideoProgress(
        page: com.microsoft.playwright.Page,
        videoName: String,
        completed: Int,
        total: Int,
        accumulatedWatched: Int
    ): Int {
        var finished = false
        var currentVideoWatched = 0
        var currentVideoDuration = 0

        while (!finished) {
            delay(POLL_INTERVAL_MS)

            val videoData = getOrTransitionFailed(videoInvestigator.investigate(page, videoName)) {
                SiteExecutionState.Failed(exception = it)
            } ?: return 0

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

        return currentVideoWatched
    }
}
