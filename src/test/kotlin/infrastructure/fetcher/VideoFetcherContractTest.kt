package infrastructure.fetcher

import domain.Video
import infrastructure.fetcher.FetcherException.VideoFetchFailedException
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class VideoFetcherContractTest {

    // region fetch success

    @Test
    fun `fetch returns success with list of videos when course page contains videos`() = runTest {
        val videos = listOf(
            Video(name = "video1.mp4", url = "https://example.com/video/1"),
            Video(name = "video2.mp4", url = "https://example.com/video/2")
        )
        val fetcher = FakeVideoFetcher(result = Result.success(videos))

        val result = fetcher.fetch(coursePage = STUB_PAGE, courseName = "Test Course")

        assertTrue(result.isSuccess)
        assertEquals(videos, result.getOrNull())
    }

    @Test
    fun `fetch returns success with empty list when course page contains no videos`() = runTest {
        val fetcher = FakeVideoFetcher(result = Result.success(emptyList()))

        val result = fetcher.fetch(coursePage = STUB_PAGE, courseName = "Test Course")

        assertTrue(result.isSuccess)
        assertEquals(emptyList(), result.getOrNull())
    }

    @Test
    fun `fetch returns videos with default values for finished, duration, and watched`() = runTest {
        val videos = listOf(
            Video(name = "video1.mp4", url = "https://example.com/video/1")
        )
        val fetcher = FakeVideoFetcher(result = Result.success(videos))

        val result = fetcher.fetch(coursePage = STUB_PAGE, courseName = "Test Course")

        assertTrue(result.isSuccess)
        val video = result.getOrNull()!!.first()
        assertEquals(false, video.finished)
        assertEquals(null, video.duration)
        assertEquals(null, video.watched)
    }

    // endregion

    // region fetch failure

    @Test
    fun `fetch returns failure with VideoFetchFailedException when playwright operation fails`() = runTest {
        val cause = RuntimeException("Element not found")
        val fetcher = FakeVideoFetcher(
            result = Result.failure(VideoFetchFailedException(courseName = "Test Course", cause = cause))
        )

        val result = fetcher.fetch(coursePage = STUB_PAGE, courseName = "Test Course")

        assertTrue(result.isFailure)
        val exception = result.exceptionOrNull()
        assertIs<VideoFetchFailedException>(exception)
        assertEquals(cause, exception.cause)
    }

    @Test
    fun `VideoFetchFailedException contains correct courseName in displayName`() {
        val exception = VideoFetchFailedException(courseName = "Advanced Math", cause = RuntimeException())

        assertEquals("收集课程 Advanced Math 的视频失败", exception.displayName)
    }

    // endregion
}

private class FakeVideoFetcher(
    private val result: Result<List<Video>>
) : VideoFetcher {
    override suspend fun fetch(coursePage: com.microsoft.playwright.Page, courseName: String): Result<List<Video>> =
        result
}

private val STUB_PAGE: com.microsoft.playwright.Page = java.lang.reflect.Proxy.newProxyInstance(
    com.microsoft.playwright.Page::class.java.classLoader,
    arrayOf(com.microsoft.playwright.Page::class.java)
) { _, _, _ -> throw NotImplementedError("STUB_PAGE") } as com.microsoft.playwright.Page
