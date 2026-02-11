package infrastructure.player

import com.microsoft.playwright.Page

class LiruVideoPlayer : VideoPlayer {
    override fun playVideo(page: Page): Result<Unit> = runCatching {
        val playButton = page.locator(".vjs-big-play-button")
        playButton.waitFor()
        if (!playButton.isVisible) {
            throw PlaybackException.PlayButtonNotFoundException()
        }
        playButton.click()
    }.recoverCatching { error ->
        if (error is PlaybackException) {
            throw error
        }
        throw PlaybackException.PlayButtonNotFoundException(error)
    }
}
