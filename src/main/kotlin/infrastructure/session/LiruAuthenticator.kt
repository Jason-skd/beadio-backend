package infrastructure.session

import com.microsoft.playwright.*
import com.microsoft.playwright.impl.TargetClosedError
import com.microsoft.playwright.options.AriaRole

class LiruAuthenticator(private val channel: String) : Authenticator {

    private var playwright: Playwright? = null
    private var browser: Browser? = null

    private companion object {
        const val LOGIN_URL = "https://moodle.scnu.edu.cn/my/"
        const val LOGIN_TIMEOUT_MS = 300_000.0
    }

    override fun authenticate(): Result<String> {
        return try {
            val pw = Playwright.create().also { playwright = it }
            browser = pw.chromium().launch(
                BrowserType.LaunchOptions().apply {
                    this.channel = this@LiruAuthenticator.channel
                    headless = false
                }
            )
            try {
                val context = browser!!.newContext()
                val page = context.newPage()

                page.navigate(LOGIN_URL)
                page.getByRole(
                    AriaRole.MENUITEM,
                    Page.GetByRoleOptions().setName("我的课程")
                ).waitFor(Locator.WaitForOptions().setTimeout(LOGIN_TIMEOUT_MS))

                Result.success(context.storageState())
            } finally {
                runCatching { browser?.close() }
            }
        } catch (_: TimeoutError) {
            Result.failure(SessionCreatingException.LoginTimeoutException())
        } catch (_: TargetClosedError) {
            Result.failure(SessionCreatingException.LoginCanceledException())
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override fun close() {
        runCatching { browser?.close() }
        runCatching { playwright?.close() }
    }
}