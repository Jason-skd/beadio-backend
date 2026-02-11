package infrastructure.player

import com.microsoft.playwright.Page

fun interface VideoPlayer {
    fun playVideo(page: Page): Result<Unit>
}
