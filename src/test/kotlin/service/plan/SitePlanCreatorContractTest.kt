package service.plan

import com.microsoft.playwright.Page
import domain.Video
import infrastructure.fetcher.CourseFetcher
import infrastructure.fetcher.FetchedCourse
import infrastructure.fetcher.FetcherException
import infrastructure.fetcher.VideoFetcher
import infrastructure.session.SessionHost
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import java.lang.reflect.Proxy
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.test.*

/**
 * SitePlanCreator 契约测试
 * 验证 fire-and-forget + 内部状态校验 + Result 返回值
 */
class SitePlanCreatorContractTest {

    private val createdCreators = mutableListOf<SitePlanCreator>()

    @AfterTest
    fun cleanup() {
        createdCreators.forEach { it.close() }
        createdCreators.clear()
    }

    // region initial state

    @Test
    fun `initial state is Idle`() {
        val creator = createCreator()

        assertEquals(SitePlanCreationState.Idle, creator.state.value)
    }

    // endregion

    // region fetchCourses state validation

    @Test
    fun `fetchCourses returns success when in Idle state`() {
        val creator = createCreator()

        val result = creator.fetchCourses()

        assertTrue(result.isSuccess)
    }

    @Test
    fun `fetchCourses returns failure with InvalidStateException when not in Idle state`() {
        runBlocking {
            val creator = createCreator()

            creator.fetchCourses()
            waitForState<SitePlanCreationState.CoursesReady>(creator)

            val result = creator.fetchCourses()

            assertTrue(result.isFailure)
            assertIs<SitePlanCreationException.InvalidStateException>(result.exceptionOrNull())
        }
    }

    @Test
    fun `fetchCourses does not change state when validation fails`() {
        runBlocking {
            val creator = createCreator()

            creator.fetchCourses()
            waitForState<SitePlanCreationState.CoursesReady>(creator)
            val stateBefore = creator.state.value

            creator.fetchCourses()

            assertEquals(stateBefore, creator.state.value)
        }
    }

    // endregion

    // region fetchCourses success

    @Test
    fun `fetchCourses transitions to CoursesReady when fetcher succeeds`() {
        runBlocking {
            val expectedCourses = listOf(
                FetchedCourse("Math", "url1"),
                FetchedCourse("English", "url2")
            )
            val creator = createCreator(
                coursesResult = Result.success(expectedCourses)
            )

            creator.fetchCourses()
            waitForState<SitePlanCreationState.CoursesReady>(creator)

            val finalState = creator.state.value
            assertIs<SitePlanCreationState.CoursesReady>(finalState)
            assertEquals(expectedCourses, finalState.courses)
        }
    }

    // endregion

    // region fetchCourses failure

    @Test
    fun `fetchCourses transitions to Failed when fetcher fails`() {
        runBlocking {
            val creator = createCreator(
                coursesResult = Result.failure(
                    FetcherException.CourseFetchFailedException("TestSite", RuntimeException("network exception"))
                )
            )

            creator.fetchCourses()
            waitForState<SitePlanCreationState.Failed>(creator)

            val finalState = creator.state.value
            assertIs<SitePlanCreationState.Failed>(finalState)
        }
    }

    // endregion

    // region fetchVideos state validation

    @Test
    fun `fetchVideos returns success when in CoursesReady state`() {
        runBlocking {
            val courses = listOf(FetchedCourse("Math", "url1"))
            val creator = createCreator(
                coursesResult = Result.success(courses),
                videosResultMap = mapOf("Math" to Result.success(listOf(Video("Lesson1", "v1"))))
            )

            creator.fetchCourses()
            waitForState<SitePlanCreationState.CoursesReady>(creator)

            val result = creator.fetchVideos(listOf(0))

            assertTrue(result.isSuccess)
        }
    }

    @Test
    fun `fetchVideos returns failure with InvalidStateException when not in CoursesReady state`() {
        val creator = createCreator()

        val result = creator.fetchVideos(listOf(0))

        assertTrue(result.isFailure)
        assertIs<SitePlanCreationException.InvalidStateException>(result.exceptionOrNull())
    }

    @Test
    fun `fetchVideos does not change state when validation fails`() {
        val creator = createCreator()
        val stateBefore = creator.state.value

        creator.fetchVideos(listOf(0))

        assertEquals(stateBefore, creator.state.value)
    }

    // endregion

    // region fetchVideos index validation

    @Test
    fun `fetchVideos returns failure with IndexOutOfBoundsException when index out of bounds`() {
        runBlocking {
            val courses = listOf(FetchedCourse("Math", "url1"))
            val creator = createCreator(
                coursesResult = Result.success(courses)
            )

            creator.fetchCourses()
            waitForState<SitePlanCreationState.CoursesReady>(creator)

            val result = creator.fetchVideos(listOf(0, 5))

            assertTrue(result.isFailure)
            assertIs<SitePlanCreationException.IndexOutOfBoundsException>(result.exceptionOrNull())
        }
    }

    @Test
    fun `fetchVideos does not change state when index validation fails`() {
        runBlocking {
            val courses = listOf(FetchedCourse("Math", "url1"))
            val creator = createCreator(
                coursesResult = Result.success(courses)
            )

            creator.fetchCourses()
            waitForState<SitePlanCreationState.CoursesReady>(creator)
            val stateBefore = creator.state.value

            creator.fetchVideos(listOf(5))

            assertEquals(stateBefore, creator.state.value)
        }
    }

    // endregion

    // region fetchVideos success

    @Test
    fun `fetchVideos transitions to VideosReady when fetcher succeeds`() {
        runBlocking {
            val courses = listOf(
                FetchedCourse("Math", "url1"),
                FetchedCourse("English", "url2")
            )
            val mathVideos = listOf(Video("Lesson1", "v1"), Video("Lesson2", "v2"))
            val englishVideos = listOf(Video("Unit1", "v3"))

            val creator = createCreator(
                coursesResult = Result.success(courses),
                videosResultMap = mapOf(
                    "Math" to Result.success(mathVideos),
                    "English" to Result.success(englishVideos)
                )
            )

            creator.fetchCourses()
            waitForState<SitePlanCreationState.CoursesReady>(creator)

            creator.fetchVideos(listOf(0, 1))
            waitForState<SitePlanCreationState.VideosReady>(creator)

            val finalState = creator.state.value
            assertIs<SitePlanCreationState.VideosReady>(finalState)
            assertEquals(2, finalState.courses.size)
            assertEquals("Math", finalState.courses[0].name)
            assertEquals(2, finalState.courses[0].videos.size)
            assertEquals("English", finalState.courses[1].name)
            assertEquals(1, finalState.courses[1].videos.size)
        }
    }

    // endregion

    // region fetchVideos failure

    @Test
    fun `fetchVideos transitions to Failed when video fetcher fails`() {
        runBlocking {
            val courses = listOf(
                FetchedCourse("Math", "url1"),
                FetchedCourse("English", "url2")
            )
            val creator = createCreator(
                coursesResult = Result.success(courses),
                videosResultMap = mapOf(
                    "Math" to Result.success(listOf(Video("Lesson1", "v1"))),
                    "English" to Result.failure(
                        FetcherException.VideoFetchFailedException("English", RuntimeException("page load failed"))
                    )
                )
            )

            creator.fetchCourses()
            waitForState<SitePlanCreationState.CoursesReady>(creator)

            creator.fetchVideos(listOf(0, 1))
            waitForTerminalState(creator)

            val finalState = creator.state.value
            assertIs<SitePlanCreationState.Failed>(finalState)
        }
    }

    // endregion

    // region fire-and-forget semantics

    @Test
    fun `fetchCourses returns immediately without waiting for completion`() {
        val creator = createCreator(
            coursesResult = Result.success(listOf(FetchedCourse("Math", "url1"))),
            fetchDelay = 100
        )

        val startTime = System.currentTimeMillis()
        val result = creator.fetchCourses()
        val elapsed = System.currentTimeMillis() - startTime

        assertTrue(result.isSuccess)
        assertTrue(elapsed < 50, "Method should return immediately, but took ${elapsed}ms")
    }

    @Test
    fun `state transitions are observable via StateFlow`() {
        runBlocking {
            val courses = listOf(FetchedCourse("Math", "url1"))
            val creator = createCreator(
                coursesResult = Result.success(courses)
            )

            val states = CopyOnWriteArrayList<SitePlanCreationState>()
            val job = launch(Dispatchers.Default) {
                creator.state.collect { states.add(it) }
            }

            delay(50)
            creator.fetchCourses()
            waitForState<SitePlanCreationState.CoursesReady>(creator)
            delay(50)

            job.cancel()

            assertTrue(states.isNotEmpty())
            assertTrue(states.any { it is SitePlanCreationState.CoursesReady })
        }
    }

    // endregion

    // region concurrency

    @Test
    fun `all Playwright operations execute on SessionHost dispatcher`() {
        runBlocking {
            val courses = listOf(FetchedCourse("Math", "url1"))
            val videos = listOf(Video("Lesson1", "v1"))

            val threadTracker = ThreadTracker()
            val creator = createCreator(
                coursesResult = Result.success(courses),
                videosResultMap = mapOf("Math" to Result.success(videos)),
                sessionHost = TestSessionHost(threadTracker)
            )

            creator.fetchCourses()
            waitForState<SitePlanCreationState.CoursesReady>(creator)

            creator.fetchVideos(listOf(0))
            waitForState<SitePlanCreationState.VideosReady>(creator)

            val threads = threadTracker.getRecordedThreads()
            assertTrue(threads.isNotEmpty(), "Should have recorded threads")
            assertEquals(1, threads.size, "All Playwright operations should run on same thread, but got: $threads")
        }
    }

    // endregion

    // region close

    @Test
    fun `close does not throw`() {
        val creator = createCreator()

        creator.close()
    }

    // endregion

    // region exception displayName

    @Test
    fun `InvalidStateException has correct displayName`() {
        val exception = SitePlanCreationException.InvalidStateException(
            expectedState = "Idle",
            actualState = "CoursesReady"
        )

        assertTrue(exception.displayName.contains("Idle"))
        assertTrue(exception.displayName.contains("CoursesReady"))
    }

    @Test
    fun `IndexOutOfBoundsException has correct displayName`() {
        val exception = SitePlanCreationException.IndexOutOfBoundsException(
            index = 5,
            size = 2
        )

        assertTrue(exception.displayName.contains("5"))
        assertTrue(exception.displayName.contains("2"))
    }

    @Test
    fun `CourseFetchFailedException has correct displayName`() {
        val exception = SitePlanCreationException.CourseFetchFailedException(
            "TestSite",
            RuntimeException("exception")
        )

        assertEquals("收集 TestSite 课程失败", exception.displayName)
    }

    @Test
    fun `VideoFetchFailedException has correct displayName`() {
        val exception = SitePlanCreationException.VideoFetchFailedException(
            "AdvancedMath",
            RuntimeException("exception")
        )

        assertEquals("收集课程 AdvancedMath 的视频失败", exception.displayName)
    }

    // endregion

    // region helper methods

    private fun createCreator(
        coursesResult: Result<List<FetchedCourse>> = Result.success(emptyList()),
        videosResultMap: Map<String, Result<List<Video>>> = emptyMap(),
        sessionHost: SessionHost = TestSessionHost(),
        fetchDelay: Long = 0
    ): SitePlanCreator {
        val creator = SitePlanCreatorImpl(
            siteName = "TestSite",
            coursePageUrl = "https://example.com/courses",
            sessionHost = sessionHost,
            courseFetcher = TestCourseFetcher(coursesResult, fetchDelay),
            videoFetcher = TestVideoFetcher(videosResultMap, fetchDelay)
        )
        createdCreators.add(creator)
        return creator
    }

    private suspend inline fun <reified T : SitePlanCreationState> waitForState(
        creator: SitePlanCreator,
        timeoutMs: Long = 1000
    ) {
        withTimeout(timeoutMs) {
            creator.state.first { it is T }
        }
    }

    private suspend fun waitForTerminalState(
        creator: SitePlanCreator,
        timeoutMs: Long = 1000
    ) {
        withTimeout(timeoutMs) {
            creator.state.first { state ->
                state is SitePlanCreationState.VideosReady || state is SitePlanCreationState.Failed
            }
        }
    }

    // endregion
}

// region Fake Implementations

private class TestCourseFetcher(
    private val result: Result<List<FetchedCourse>>,
    private val delayMs: Long = 0
) : CourseFetcher {
    override suspend fun fetch(page: Page, siteName: String): Result<List<FetchedCourse>> {
        if (delayMs > 0) delay(delayMs)
        return result
    }
}

private class TestVideoFetcher(
    private val resultsMap: Map<String, Result<List<Video>>>,
    private val delayMs: Long = 0
) : VideoFetcher {
    override suspend fun fetch(coursePage: Page, courseName: String): Result<List<Video>> {
        if (delayMs > 0) delay(delayMs)
        return resultsMap[courseName] ?: Result.success(emptyList())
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
            if (method.name == "navigate") null else null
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
