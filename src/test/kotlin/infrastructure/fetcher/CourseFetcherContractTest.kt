package infrastructure.fetcher

import infrastructure.fetcher.FetcherException.CourseFetchFailedException
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class CourseFetcherContractTest {

    // region fetch success

    @Test
    fun `fetch returns success with list of courses when page contains courses`() = runTest {
        val courses = listOf(
            FetchedCourse(name = "Course 1", url = "https://example.com/course/1"),
            FetchedCourse(name = "Course 2", url = "https://example.com/course/2")
        )
        val fetcher = FakeCourseFetcher(result = Result.success(courses))

        val result = fetcher.fetch(page = STUB_PAGE, siteName = "TestSite")

        assertTrue(result.isSuccess)
        assertEquals(courses, result.getOrNull())
    }

    @Test
    fun `fetch returns success with empty list when page contains no courses`() = runTest {
        val fetcher = FakeCourseFetcher(result = Result.success(emptyList()))

        val result = fetcher.fetch(page = STUB_PAGE, siteName = "TestSite")

        assertTrue(result.isSuccess)
        assertEquals(emptyList(), result.getOrNull())
    }

    // endregion

    // region fetch failure

    @Test
    fun `fetch returns failure with CourseFetchFailedException when playwright operation fails`() = runTest {
        val cause = RuntimeException("Element not found")
        val fetcher = FakeCourseFetcher(
            result = Result.failure(CourseFetchFailedException(siteName = "TestSite", cause = cause))
        )

        val result = fetcher.fetch(page = STUB_PAGE, siteName = "TestSite")

        assertTrue(result.isFailure)
        val exception = result.exceptionOrNull()
        assertIs<CourseFetchFailedException>(exception)
        assertEquals(cause, exception.cause)
    }

    @Test
    fun `CourseFetchFailedException contains correct siteName in displayName`() {
        val exception = CourseFetchFailedException(siteName = "Liru", cause = RuntimeException())

        assertEquals("收集 Liru 课程失败", exception.displayName)
    }

    // endregion
}

private class FakeCourseFetcher(
    private val result: Result<List<FetchedCourse>>
) : CourseFetcher {
    override suspend fun fetch(page: com.microsoft.playwright.Page, siteName: String): Result<List<FetchedCourse>> =
        result
}

private val STUB_PAGE: com.microsoft.playwright.Page = java.lang.reflect.Proxy.newProxyInstance(
    com.microsoft.playwright.Page::class.java.classLoader,
    arrayOf(com.microsoft.playwright.Page::class.java)
) { _, _, _ -> throw NotImplementedError("STUB_PAGE") } as com.microsoft.playwright.Page
