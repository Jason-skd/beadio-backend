package service.investigation

import domain.Course
import infrastructure.investigator.VideoData
import infrastructure.investigator.VideoInvestigator
import infrastructure.session.SessionHost
import kotlinx.coroutines.*
import mu.KLogger
import mu.KotlinLogging
import util.state.AbstractStateMachine

/**
 * SiteInvestigator 实现
 * 对单个网站的所有未收集视频进行信息收集
 *
 * 在 sessionHost.dispatcher 上并发执行，各协程通过挂起点交替运行
 * 每个协程之间使用 INVESTIGATE_DELAY_MS 延迟启动以避免瞬间并发过高
 */
class SiteInvestigatorImpl(
    private val sessionHost: SessionHost,
    private val videoInvestigator: VideoInvestigator,
    private val courses: Map<String, Course>
) : SiteInvestigator, AbstractStateMachine<SiteInvestigationState>(SiteInvestigationState.Idle) {

    companion object {
        const val INVESTIGATE_DELAY_MS = 2000L
    }

    override val logger: KLogger = KotlinLogging.logger {}

    private val scope = CoroutineScope(sessionHost.dispatcher + SupervisorJob())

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

                        val page = sessionHost.newPage(video.url).getOrElse { error ->
                            transitionTo(
                                SiteInvestigationState.Failed(
                                    displayName = "创建页面失败",
                                    exception = SiteInvestigationException.VideoInvestigationFailedException(
                                        videoName,
                                        error
                                    ),
                                    results = results.toSnapshot()
                                )
                            )
                            jobs.forEach { it.cancel() }
                            return@launch
                        }

                        page.use { page ->
                            val videoData = videoInvestigator.investigate(page, videoName).getOrElse { error ->
                                transitionTo(
                                    SiteInvestigationState.Failed(
                                        displayName = "视频 $videoName 信息收集失败",
                                        exception = SiteInvestigationException.VideoInvestigationFailedException(
                                            videoName,
                                            error
                                        ),
                                        results = results.toSnapshot()
                                    )
                                )
                                jobs.forEach { it.cancel() }
                                return@launch
                            }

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
                        displayName = e.message ?: "未知错误",
                        exception = e,
                        results = results.toSnapshot()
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

    private fun isFullyCollected(video: domain.Video): Boolean {
        return video.duration != null && video.watched != null
    }

    private fun MutableMap<String, MutableMap<String, VideoData>>.toSnapshot(): Map<String, Map<String, VideoData>> {
        return synchronized(this) {
            this.mapValues { (_, inner) -> inner.toMap() }
        }
    }
}
