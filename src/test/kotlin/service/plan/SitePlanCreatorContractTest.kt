package service.plan

import com.microsoft.playwright.Page
import domain.Video
import infrastructure.fetcher.CourseFetcher
import infrastructure.fetcher.FetchedCourse
import infrastructure.fetcher.FetcherException
import infrastructure.fetcher.VideoFetcher
import infrastructure.session.SessionHost
import kotlinx.coroutines.*
import java.lang.reflect.Proxy
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.test.*

/**
 * SitePlanCreator 契约测试
 * 使用 SitePlanCreatorImpl 验证接口契约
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

            creator.fetchCourses("https://example.com/courses")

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

            creator.fetchCourses("https://example.com/courses")

            val finalState = creator.state.value
            assertIs<SitePlanCreationState.Failed>(finalState)
        }
    }

    @Test
    fun `fetchCourses throws when not in Idle state`() {
        runBlocking {
            val creator = createCreator()

            // First fetchCourses to transition to CoursesReady
            creator.fetchCourses("https://example.com/courses")
            assertIs<SitePlanCreationState.CoursesReady>(creator.state.value)

            // Second fetchCourses should throw
            assertFailsWith<IllegalStateException> {
                creator.fetchCourses("https://example.com/courses")
            }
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

            creator.fetchCourses("https://example.com/courses")
            creator.fetchVideos(listOf(0, 1))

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

            creator.fetchCourses("https://example.com/courses")
            creator.fetchVideos(listOf(0, 1))

            val finalState = creator.state.value
            assertIs<SitePlanCreationState.Failed>(finalState)
        }
    }

    @Test
    fun `fetchVideos throws when index out of bounds`() {
        runBlocking {
            val courses = listOf(FetchedCourse("Math", "url1"))
            val creator = createCreator(
                coursesResult = Result.success(courses)
            )

            creator.fetchCourses("https://example.com/courses")

            assertFailsWith<IllegalStateException> {
                creator.fetchVideos(listOf(0, 5))
            }
        }
    }

    @Test
    fun `fetchVideos throws when not in CoursesReady state`() {
        runBlocking {
            val creator = createCreator()

            assertFailsWith<IllegalStateException> {
                creator.fetchVideos(listOf(0))
            }
        }
    }

    // endregion

    // region state flow transitions

    @Test
    fun `full success flow ends in VideosReady state`() {
        runBlocking {
            val courses = listOf(FetchedCourse("Math", "url1"))
            val videos = listOf(Video("Lesson1", "v1"))
            val creator = createCreator(
                coursesResult = Result.success(courses),
                videosResultMap = mapOf("Math" to Result.success(videos))
            )

            creator.fetchCourses("https://example.com/courses")
            creator.fetchVideos(listOf(0))

            assertIs<SitePlanCreationState.VideosReady>(creator.state.value)
        }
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

            delay(50) // Let collector start
            creator.fetchCourses("https://example.com/courses")
            delay(50) // Let state propagate

            job.cancel()

            // Should have collected at least Idle and CoursesReady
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
                sessionHost = FakeSessionHost(threadTracker)
            )

            creator.fetchCourses("https://example.com/courses")
            creator.fetchVideos(listOf(0))

            // Verify all operations ran on same dispatcher thread
            val threads = threadTracker.getRecordedThreads()
            assertTrue(threads.isNotEmpty())
            assertEquals(1, threads.size, "All Playwright operations should run on same thread")
        }
    }

    // endregion

    // region close

    @Test
    fun `close does not throw`() {
        val creator = createCreator()

        // If close() throws, test will fail automatically
        creator.close()
    }

    // endregion

    // region exception displayName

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
        sessionHost: SessionHost = FakeSessionHost()
    ): SitePlanCreator {
        val creator = SitePlanCreatorImpl(
            siteName = "TestSite",
            sessionHost = sessionHost,
            courseFetcher = FakeCourseFetcher(coursesResult),
            videoFetcher = FakeVideoFetcher(videosResultMap)
        )
        createdCreators.add(creator)
        return creator
    }

    // endregion
}

// region Fake Implementations

private class FakeCourseFetcher(
    private val result: Result<List<FetchedCourse>>
) : CourseFetcher {
    override suspend fun fetch(page: Page, siteName: String): Result<List<FetchedCourse>> {
        return result
    }
}

private class FakeVideoFetcher(
    private val resultsMap: Map<String, Result<List<Video>>>
) : VideoFetcher {
    override suspend fun fetch(coursePage: Page, courseName: String): Result<List<Video>> {
        return resultsMap[courseName] ?: Result.success(emptyList())
    }
}

private class FakeSessionHost(
    private val threadTracker: ThreadTracker? = null
) : SessionHost {
    private val singleThreadDispatcher = Dispatchers.IO.limitedParallelism(1)

    override val dispatcher: CoroutineDispatcher = singleThreadDispatcher

    override fun newPage(url: String): Result<Page> {
        threadTracker?.recordThread()
        val stubPage = Proxy.newProxyInstance(
            Page::class.java.classLoader,
            arrayOf(Page::class.java)
        ) { _, _, _ -> null } as Page
        return Result.success(stubPage)
    }

    override fun isAuthenticated(): Result<Unit> = Result.success(Unit)

    override fun close() {}
}

private class ThreadTracker {
    private val threads = ConcurrentHashMap.newKeySet<String>()

    fun recordThread() {
        threads.add(Thread.currentThread().name)
    }

    fun getRecordedThreads(): Set<String> = threads.toSet()
}

// endregion
