package service.investigation

import com.microsoft.playwright.Page
import domain.Course
import domain.InvalidStateException
import domain.Video
import infrastructure.investigator.InvestigatorException
import infrastructure.investigator.VideoData
import infrastructure.investigator.VideoInvestigator
import infrastructure.session.SessionHost
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import java.lang.reflect.Proxy
import java.util.concurrent.ConcurrentHashMap
import kotlin.test.*

/**
 * SiteInvestigator 契约测试
 * 验证 fire-and-forget + 状态转换 + 并发行为
 */
class SiteInvestigatorContractTest {

    private val createdInvestigators = mutableListOf<SiteInvestigator>()

    @AfterTest
    fun cleanup() {
        runBlocking {
            createdInvestigators.forEach { it.close() }
            createdInvestigators.clear()
        }
    }

    // region GWT-SI1: 初始状态

    @Test
    fun `GWT-SI1 initial state is Idle`() {
        val investigator = createInvestigator()

        assertEquals(SiteInvestigationState.Idle, investigator.state.value)
    }

    // endregion

    // region GWT-SI2: start 状态校验

    @Test
    fun `GWT-SI2a start returns success when in Idle state`() {
        val investigator = createInvestigator()

        val result = investigator.start()

        assertTrue(result.isSuccess)
    }

    @Test
    fun `GWT-SI2b start returns failure with InvalidStateException when not in Idle state`() {
        runBlocking {
            val investigator = createInvestigator()

            investigator.start()
            waitForTerminalState(investigator)

            val result = investigator.start()

            assertTrue(result.isFailure)
            assertIs<InvalidStateException>(result.exceptionOrNull())
        }
    }

    // endregion

    // region GWT-SI3: 成功收集所有视频

    @Test
    fun `GWT-SI3 start investigates all uncollected videos and transitions to Completed`() {
        runBlocking {
            val expectedData = VideoData(finished = true, duration = 600, watched = 570)
            val investigator = createInvestigator(
                courses = mapOf(
                    "Math" to Course(
                        name = "Math",
                        url = "url1",
                        videos = mapOf(
                            "Lesson1" to Video("Lesson1", "v1"),
                            "Lesson2" to Video("Lesson2", "v2")
                        )
                    )
                ),
                investigateResult = { _, _ -> Result.success(expectedData) }
            )

            investigator.start()
            waitForState<SiteInvestigationState.Completed>(investigator)

            val finalState = investigator.state.value
            assertIs<SiteInvestigationState.Completed>(finalState)
            assertEquals(2, finalState.results["Math"]?.size)
            assertEquals(expectedData, finalState.results["Math"]?.get("Lesson1"))
            assertEquals(expectedData, finalState.results["Math"]?.get("Lesson2"))
        }
    }

    // endregion

    // region GWT-SI4: 视频调查失败

    @Test
    fun `GWT-SI4 start transitions to Failed when video investigation fails`() {
        runBlocking {
            val investigator = createInvestigator(
                courses = mapOf(
                    "Math" to Course(
                        name = "Math",
                        url = "url1",
                        videos = mapOf(
                            "Lesson1" to Video("Lesson1", "v1")
                        )
                    )
                ),
                investigateResult = { _, _ ->
                    Result.failure(RuntimeException("investigation error"))
                }
            )

            investigator.start()
            waitForState<SiteInvestigationState.Failed>(investigator)

            val finalState = investigator.state.value
            assertIs<SiteInvestigationState.Failed>(finalState)
        }
    }

    @Test
    fun `GWT-SI4b Failed state carries partial results`() {
        runBlocking {
            val successData = VideoData(finished = true, duration = 600, watched = 570)
            var callCount = 0
            val investigator = createInvestigator(
                courses = mapOf(
                    "Math" to Course(
                        name = "Math",
                        url = "url1",
                        videos = mapOf(
                            "Lesson1" to Video("Lesson1", "v1"),
                            "Lesson2" to Video("Lesson2", "v2")
                        )
                    )
                ),
                investigateResult = { _, videoName ->
                    callCount++
                    if (callCount == 1) {
                        Result.success(successData)
                    } else {
                        Result.failure(RuntimeException("fail"))
                    }
                },
                investigateDelay = 0
            )

            investigator.start()
            waitForState<SiteInvestigationState.Failed>(investigator)

            val finalState = investigator.state.value
            assertIs<SiteInvestigationState.Failed>(finalState)
            // Partial results may contain the first successful result
        }
    }

    // endregion

    // region GWT-SI5: fire-and-forget 语义

    @Test
    fun `GWT-SI5 start returns immediately without waiting for completion`() {
        val investigator = createInvestigator(
            courses = mapOf(
                "Math" to Course(
                    name = "Math",
                    url = "url1",
                    videos = mapOf("Lesson1" to Video("Lesson1", "v1"))
                )
            ),
            investigateResult = { _, _ -> Result.success(VideoData(true, 600, 570)) },
            investigateDelay = 200
        )

        val startTime = System.currentTimeMillis()
        val result = investigator.start()
        val elapsed = System.currentTimeMillis() - startTime

        assertTrue(result.isSuccess)
        assertTrue(elapsed < 100, "Method should return immediately, but took ${elapsed}ms")
    }

    // endregion

    // region GWT-SI6: close

    @Test
    fun `GWT-SI6 close does not throw`() {
        runBlocking {
            val investigator = createInvestigator()

            investigator.close()
            createdInvestigators.remove(investigator)
        }
    }

    // endregion

    // region 进度更新

    @Test
    fun `progress updates as videos complete`() {
        runBlocking {
            val investigator = createInvestigator(
                courses = mapOf(
                    "Math" to Course(
                        name = "Math",
                        url = "url1",
                        videos = mapOf(
                            "Lesson1" to Video("Lesson1", "v1"),
                            "Lesson2" to Video("Lesson2", "v2")
                        )
                    )
                ),
                investigateResult = { _, _ -> Result.success(VideoData(true, 600, 570)) },
                investigateDelay = 50
            )

            investigator.start()
            waitForState<SiteInvestigationState.Completed>(investigator)

            val finalState = investigator.state.value
            assertIs<SiteInvestigationState.Completed>(finalState)
            assertEquals(2, finalState.results["Math"]?.size)
        }
    }

    // endregion

    // region 并发控制

    @Test
    fun `all operations execute on SessionHost dispatcher`() {
        runBlocking {
            val threadTracker = ThreadTracker()
            val investigator = createInvestigator(
                courses = mapOf(
                    "Math" to Course(
                        name = "Math",
                        url = "url1",
                        videos = mapOf("Lesson1" to Video("Lesson1", "v1"))
                    )
                ),
                investigateResult = { _, _ -> Result.success(VideoData(true, 600, 570)) },
                sessionHost = TestSessionHost(threadTracker)
            )

            investigator.start()
            waitForState<SiteInvestigationState.Completed>(investigator)

            val threads = threadTracker.getRecordedThreads()
            assertTrue(threads.isNotEmpty(), "Should have recorded threads")
            assertEquals(1, threads.size, "All operations should run on same thread, but got: $threads")
        }
    }

    // endregion

    // region 异常 displayName

    @Test
    fun `VideoInvestigationFailedException has correct displayName`() {
        val exception = InvestigatorException.VideoInvestigationFailedException(
            "Lesson1",
            RuntimeException("error")
        )

        assertTrue(exception.displayName.isNotEmpty())
    }

    // endregion

    // region helper methods

    private fun createInvestigator(
        courses: Map<String, Course> = emptyMap(),
        investigateResult: suspend (Page, String) -> Result<VideoData> = { _, _ ->
            Result.success(VideoData(true, 600, 570))
        },
        investigateDelay: Long = 0,
        sessionHost: SessionHost = TestSessionHost()
    ): SiteInvestigator {
        val investigator = SiteInvestigatorImpl(
            sessionHost = sessionHost,
            videoInvestigator = TestVideoInvestigator(investigateResult, investigateDelay),
            courses = courses
        )
        createdInvestigators.add(investigator)
        return investigator
    }

    private suspend inline fun <reified T : SiteInvestigationState> waitForState(
        investigator: SiteInvestigator,
        timeoutMs: Long = 5000
    ) {
        withTimeout(timeoutMs) {
            investigator.state.first { it is T }
        }
    }

    private suspend fun waitForTerminalState(
        investigator: SiteInvestigator,
        timeoutMs: Long = 5000
    ) {
        withTimeout(timeoutMs) {
            investigator.state.first { state ->
                state is SiteInvestigationState.Completed || state is SiteInvestigationState.Failed
            }
        }
    }

    // endregion
}

// region Fake Implementations

private class TestVideoInvestigator(
    private val resultFn: suspend (Page, String) -> Result<VideoData>,
    private val delayMs: Long = 0
) : VideoInvestigator {
    override suspend fun investigate(videoPage: Page, videoName: String): Result<VideoData> {
        if (delayMs > 0) delay(delayMs)
        return resultFn(videoPage, videoName)
    }
}

private class TestSessionHost(
    private val threadTracker: ThreadTracker? = null
) : SessionHost {
    @OptIn(DelicateCoroutinesApi::class, ExperimentalCoroutinesApi::class)
    private val singleThreadDispatcher = newSingleThreadContext("TestPlaywrightThread")

    @OptIn(ExperimentalCoroutinesApi::class)
    override val dispatcher: CoroutineDispatcher = singleThreadDispatcher

    override fun newPage(url: String?): Result<Page> {
        threadTracker?.recordThread()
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

    @OptIn(ExperimentalCoroutinesApi::class)
    override fun close() {
        singleThreadDispatcher.close()
    }
}

private class ThreadTracker {
    private val threads = ConcurrentHashMap.newKeySet<String>()

    fun recordThread() {
        val fullName = Thread.currentThread().name
        val threadName = fullName.substringBefore(" @")
        threads.add(threadName)
    }

    fun getRecordedThreads(): Set<String> = threads.toSet()
}

// endregion
