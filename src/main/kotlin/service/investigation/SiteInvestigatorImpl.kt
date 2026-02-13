package service.investigation

import domain.Course
import infrastructure.investigator.VideoData
import infrastructure.investigator.VideoInvestigator
import infrastructure.session.SessionHost
import kotlinx.coroutines.*
import util.state.AbstractStateMachine

class SiteInvestigatorImpl(
    private val sessionHost: SessionHost,
    private val videoInvestigator: VideoInvestigator,
    private val courses: Map<String, Course>
) : SiteInvestigator, AbstractStateMachine<SiteInvestigationState>(
    SiteInvestigationState.Idle,
    dispatcher = sessionHost.dispatcher
) {

    companion object {
        const val INVESTIGATE_DELAY_MS = 2000L
    }

    override fun start(): Result<Unit> {
        requireState<SiteInvestigationState.Idle>().getOrElse { return Result.failure(it) }

        val videoEntries = courses.flatMap { (courseName, course) ->
            course.videos.filter { (_, video) -> !isFullyCollected(video) }
                .map { (videoName, video) -> Triple(courseName, videoName, video) }
        }

        val total = videoEntries.size
        val results = mutableMapOf<String, MutableMap<String, VideoData>>()
        var completed = 0

        transitionTo(SiteInvestigationState.Investigating(0, total, emptyMap()))

        scope.launch {
            try {
                val jobs = mutableListOf<Job>()

                for ((index, entry) in videoEntries.withIndex()) {
                    val (courseName, videoName, video) = entry

                    val job = launch {
                        delay(index.toLong() * INVESTIGATE_DELAY_MS)

                        val page = getOrTransitionFailed(sessionHost.newPage(video.url)) { error ->
                            SiteInvestigationState.Failed(
                                exception = error,
                                results = results.toSnapshot()
                            )
                        } ?: run { jobs.forEach { it.cancel() }; return@launch }

                        page.use { page ->
                            val videoData =
                                getOrTransitionFailed(videoInvestigator.investigate(page, videoName)) { error ->
                                    SiteInvestigationState.Failed(
                                        exception = error,
                                        results = results.toSnapshot()
                                    )
                                } ?: run { jobs.forEach { it.cancel() }; return@launch }

                            synchronized(results) {
                                results.getOrPut(courseName) { mutableMapOf() }[videoName] = videoData
                                completed++
                            }

                            transitionTo(
                                SiteInvestigationState.Investigating(completed, total, results.toSnapshot())
                            )
                        }
                    }

                    jobs.add(job)
                }
                jobs.joinAll()

                if (completed == total) {
                    transitionTo(SiteInvestigationState.Completed(results.toSnapshot()))
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                transitionTo(
                    SiteInvestigationState.Failed(
                        exception = e,
                        results = results.toSnapshot()
                    )
                )
            }
        }

        return Result.success(Unit)
    }

    private fun isFullyCollected(video: domain.Video): Boolean {
        return video.duration != null && video.watched != null
    }

    private fun MutableMap<String, MutableMap<String, VideoData>>.toSnapshot(): Map<String, Map<String, VideoData>> {
        return synchronized(this) {
            this.mapValues { (_, inner) -> inner.toMap() }
        }
    }
}
