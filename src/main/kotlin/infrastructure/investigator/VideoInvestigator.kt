package infrastructure.investigator

import com.microsoft.playwright.Page

fun interface VideoInvestigator {
    suspend fun investigate(videoPage: Page, videoName: String): Result<VideoData>
}