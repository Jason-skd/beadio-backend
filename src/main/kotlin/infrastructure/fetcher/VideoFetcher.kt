package infrastructure.fetcher

import com.microsoft.playwright.Page
import domain.Video

fun interface VideoFetcher {
    suspend fun fetch(coursePage: Page, courseName: String): Result<List<Video>>
}
