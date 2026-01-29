package infrastructure.session

import com.microsoft.playwright.Browser
import com.microsoft.playwright.BrowserContext
import com.microsoft.playwright.BrowserType
import com.microsoft.playwright.Page
import com.microsoft.playwright.Playwright
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers

abstract class AbstractSessionHost(
    token: String,
    browserConfig: BrowserConfig
) : SessionHost {

    override val dispatcher: CoroutineDispatcher = Dispatchers.IO.limitedParallelism(1)

    private val playwright: Playwright = Playwright.create()

    private val browser: Browser = playwright.chromium().launch(
        BrowserType.LaunchOptions().apply {
            channel = browserConfig.channel
            headless = browserConfig.headless
        }
    )

    private val context: BrowserContext = browser.newContext(
        Browser.NewContextOptions().setStorageState(token)
    )

    private var closed = false

    override fun newPage(url: String): Result<Page> {
        return try {
            val page = context.newPage().apply { navigate(url) }
            Result.success(page)
        } catch (e: Exception) {
            Result.failure(SessionException.UnknownPlaywrightException(cause = e))
        }
    }

    abstract override fun isAuthenticated(): Result<Unit>

    override fun close() {
        if (closed) return
        closed = true
        runCatching { playwright.close() }
    }
}