package infrastructure.fetcher

import com.microsoft.playwright.Page

fun interface CourseFetcher {
    suspend fun fetch(page: Page, siteName: String): Result<List<FetchedCourse>>
}
