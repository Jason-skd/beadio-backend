package infrastructure.player

import com.microsoft.playwright.Page
import java.lang.reflect.Proxy
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * VideoPlayer 契约测试
 */
class VideoPlayerContractTest {

    @Test
    fun `playVideo returns success when play button is found and clicked`() {
        val player = TestVideoPlayer { Result.success(Unit) }

        val result = player.playVideo(createStubPage())

        assertTrue(result.isSuccess)
    }

    @Test
    fun `playVideo returns failure when play button is not found`() {
        val player = TestVideoPlayer { Result.failure(PlaybackException.PlayButtonNotFoundException()) }

        val result = player.playVideo(createStubPage())

        assertTrue(result.isFailure)
    }

    @Test
    fun `PlayButtonNotFoundException has correct displayName`() {
        val exception = PlaybackException.PlayButtonNotFoundException()

        assertTrue(exception.displayName.isNotEmpty())
    }

    // region helper methods

    private fun createStubPage(): Page {
        return Proxy.newProxyInstance(
            Page::class.java.classLoader,
            arrayOf(Page::class.java)
        ) { _, _, _ -> null } as Page
    }

    // endregion
}

// region Fake Implementation

private class TestVideoPlayer(
    private val resultFn: (Page) -> Result<Unit>
) : VideoPlayer {
    override fun playVideo(page: Page): Result<Unit> {
        return resultFn(page)
    }
}

// endregion
