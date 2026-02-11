package service.execution

import com.microsoft.playwright.Page
import domain.Course
import domain.InvalidStateException
import domain.Video
import infrastructure.investigator.VideoData
import infrastructure.investigator.VideoInvestigator
import infrastructure.player.VideoPlayer
import infrastructure.session.SessionHost
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import java.lang.reflect.Proxy
import java.util.concurrent.ConcurrentHashMap
import kotlin.test.*

/**
 * SiteExecutor 契约测试
 * 验证 fire-and-forget + 状态转换 + 顺序播放 + 轮询检查
 */
class SiteExecutorContractTest {

    private val createdExecutors = mutableListOf<SiteExecutor>()

    @AfterTest
    fun cleanup() {
        createdExecutors.forEach { it.close() }
        createdExecutors.clear()
    }

    // region GWT-SE1: 初始状态

    @Test
    fun `GWT-SE1 initial state is Idle`() {
        val executor = createExecutor()

        assertEquals(SiteExecutionState.Idle, executor.state.value)
    }

    // endregion

    // region GWT-SE2: start 状态校验

    @Test
    fun `GWT-SE2a start returns success when in Idle state`() {
        val executor = createExecutor()

        val result = executor.start()

        assertTrue(result.isSuccess)
    }

    @Test
    fun `GWT-SE2b start returns failure with InvalidStateException when not in Idle state`() {
        runBlocking {
            val executor = createExecutor()

            executor.start()
            waitForTerminalState(executor)

            val result = executor.start()

            assertTrue(result.isFailure)
            assertIs<InvalidStateException>(result.exceptionOrNull())
        }
    }

    // endregion

    // region GWT-SE3: 成功播放所有视频

    @Test
    fun `GWT-SE3 start plays all unfinished videos and transitions to Completed`() {
        runBlocking {
            val executor = createExecutor(
                courses = mapOf(
                    "Math" to Course(
                        name = "Math",
                        url = "url1",
                        videos = mapOf(
                            "Lesson1" to Video("Lesson1", "v1", finished = false, duration = 600, watched = 0),
                            "Lesson2" to Video("Lesson2", "v2", finished = false, duration = 600, watched = 0)
                        )
                    )
                ),
                playResult = { Result.success(Unit) },
                investigateResult = { _, _ -> Result.success(VideoData(finished = true, duration = 600, watched = 600)) }
            )

            executor.start()
            waitForState<SiteExecutionState.Completed>(executor)

            val finalState = executor.state.value
            assertIs<SiteExecutionState.Completed>(finalState)
            assertEquals(2, finalState.total)
            assertEquals(1200, finalState.siteWatched)
            assertEquals(1200, finalState.siteDuration)
        }
    }

    // endregion

    // region GWT-SE4: 播放失败

    @Test
    fun `GWT-SE4 start transitions to Failed when video playback fails`() {
        runBlocking {
            val executor = createExecutor(
                courses = mapOf(
                    "Math" to Course(
                        name = "Math",
                        url = "url1",
                        videos = mapOf(
                            "Lesson1" to Video("Lesson1", "v1", finished = false)
                        )
                    )
                ),
                playResult = { Result.failure(RuntimeException("playback error")) }
            )

            executor.start()
            waitForState<SiteExecutionState.Failed>(executor)

            val finalState = executor.state.value
            assertIs<SiteExecutionState.Failed>(finalState)
        }
    }

    // endregion

    // region GWT-SE5: fire-and-forget 语义

    @Test
    fun `GWT-SE5 start returns immediately without waiting for completion`() {
        val executor = createExecutor(
            courses = mapOf(
                "Math" to Course(
                    name = "Math",
                    url = "url1",
                    videos = mapOf("Lesson1" to Video("Lesson1", "v1", finished = false))
                )
            ),
            playResult = { Result.success(Unit) },
            investigateResult = { _, _ -> Result.success(VideoData(finished = true, duration = 600, watched = 600)) },
            pollDelay = 200
        )

        val startTime = System.currentTimeMillis()
        val result = executor.start()
        val elapsed = System.currentTimeMillis() - startTime

        assertTrue(result.isSuccess)
        assertTrue(elapsed < 100, "Method should return immediately, but took ${elapsed}ms")
    }

    // endregion

    // region GWT-SE6: close

    @Test
    fun `GWT-SE6 close does not throw`() {
        val executor = createExecutor()

        executor.close()
        createdExecutors.remove(executor)
    }

    // endregion

    // region 进度更新

    @Test
    fun `progress updates during execution`() {
        runBlocking {
            var pollCount = 0
            val executingStates = mutableListOf<SiteExecutionState.Executing>()
            val executor = createExecutor(
                courses = mapOf(
                    "Math" to Course(
                        name = "Math",
                        url = "url1",
                        videos = mapOf(
                            "Lesson1" to Video("Lesson1", "v1", finished = false, duration = 600, watched = 0)
                        )
                    )
                ),
                playResult = { Result.success(Unit) },
                investigateResult = { _, _ ->
                    pollCount++
                    if (pollCount >= 2) {
                        Result.success(VideoData(finished = true, duration = 600, watched = 600))
                    } else {
                        Result.success(VideoData(finished = false, duration = 600, watched = 300))
                    }
                },
                pollDelay = 50
            )

            val collectJob = launch {
                executor.state.collect { state ->
                    if (state is SiteExecutionState.Executing) {
                        executingStates.add(state)
                    }
                }
            }

            executor.start()
            waitForState<SiteExecutionState.Completed>(executor)
            collectJob.cancel()

            assertTrue(pollCount >= 2, "Should poll multiple times")
            assertTrue(executingStates.isNotEmpty(), "Should have intermediate Executing states")

            val firstExecuting = executingStates.first()
            assertEquals("Lesson1", firstExecuting.currentVideoName)
            assertEquals(300, firstExecuting.currentVideoWatched)
            assertEquals(600, firstExecuting.currentVideoDuration)
            assertEquals(300, firstExecuting.siteWatched)
            assertEquals(600, firstExecuting.siteDuration)
        }
    }

    // endregion

    // region 顺序执行

    @Test
    fun `videos are played sequentially`() {
        runBlocking {
            val playOrder = mutableListOf<String>()
            val executor = createExecutor(
                courses = mapOf(
                    "Math" to Course(
                        name = "Math",
                        url = "url1",
                        videos = mapOf(
                            "Lesson1" to Video("Lesson1", "v1", finished = false),
                            "Lesson2" to Video("Lesson2", "v2", finished = false)
                        )
                    )
                ),
                playResult = { page ->
                    // Extract video name from page URL or track call order
                    playOrder.add("video${playOrder.size + 1}")
                    Result.success(Unit)
                },
                investigateResult = { _, _ -> Result.success(VideoData(finished = true, duration = 600, watched = 600)) }
            )

            executor.start()
            waitForState<SiteExecutionState.Completed>(executor)

            assertEquals(2, playOrder.size)
        }
    }

    // endregion

    // region 异常 displayName

    @Test
    fun `VideoPlaybackFailedException has correct displayName`() {
        val exception = SiteExecutionException.VideoPlaybackFailedException(
            "Lesson1",
            RuntimeException("error")
        )

        assertTrue(exception.displayName.contains("Lesson1"))
    }

    @Test
    fun `VideoInvestigationFailedException has correct displayName`() {
        val exception = SiteExecutionException.VideoInvestigationFailedException(
            "Lesson1",
            RuntimeException("error")
        )

        assertTrue(exception.displayName.contains("Lesson1"))
    }

    // endregion

    // region helper methods

    private fun createExecutor(
        courses: Map<String, Course> = emptyMap(),
        playResult: (Page) -> Result<Unit> = { Result.success(Unit) },
        investigateResult: suspend (Page, String) -> Result<VideoData> = { _, _ ->
            Result.success(VideoData(true, 600, 600))
        },
        pollDelay: Long = 0,
        sessionHost: SessionHost = TestExecutorSessionHost()
    ): SiteExecutor {
        val executor = SiteExecutorImpl(
            sessionHost = sessionHost,
            videoPlayer = TestVideoPlayer(playResult),
            videoInvestigator = TestVideoInvestigator(investigateResult, pollDelay),
            courses = courses
        )
        createdExecutors.add(executor)
        return executor
    }

    private suspend inline fun <reified T : SiteExecutionState> waitForState(
        executor: SiteExecutor,
        timeoutMs: Long = 5000
    ) {
        withTimeout(timeoutMs) {
            executor.state.first { it is T }
        }
    }

    private suspend fun waitForTerminalState(
        executor: SiteExecutor,
        timeoutMs: Long = 5000
    ) {
        withTimeout(timeoutMs) {
            executor.state.first { state ->
                state is SiteExecutionState.Completed || state is SiteExecutionState.Failed
            }
        }
    }

    // endregion
}

// region Fake Implementations

private class TestVideoPlayer(
    private val resultFn: (Page) -> Result<Unit>
) : VideoPlayer {
    override fun playVideo(page: Page): Result<Unit> {
        return resultFn(page)
    }
}

private class TestVideoInvestigator(
    private val resultFn: suspend (Page, String) -> Result<VideoData>,
    private val delayMs: Long = 0
) : VideoInvestigator {
    override suspend fun investigate(videoPage: Page, videoName: String): Result<VideoData> {
        if (delayMs > 0) delay(delayMs)
        return resultFn(videoPage, videoName)
    }
}

private class TestExecutorSessionHost : SessionHost {
    @OptIn(DelicateCoroutinesApi::class, ExperimentalCoroutinesApi::class)
    private val singleThreadDispatcher = newSingleThreadContext("TestPlaywrightThread")

    override val dispatcher: CoroutineDispatcher
        get() = singleThreadDispatcher

    override fun newPage(url: String?): Result<Page> {
        val stubPage = Proxy.newProxyInstance(
            Page::class.java.classLoader,
            arrayOf(Page::class.java)
        ) { _, method, _ ->
            when (method.name) {
                "navigate" -> null
                "close" -> null
                else -> null
            }
        } as Page
        return Result.success(stubPage)
    }

    override fun isAuthenticated(): Result<Unit> = Result.success(Unit)

    override fun close() {
        singleThreadDispatcher.close()
    }
}

// endregion
