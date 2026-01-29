package infrastructure.session

import com.microsoft.playwright.*
import com.microsoft.playwright.impl.TargetClosedError
import com.microsoft.playwright.options.AriaRole

object LiruAuthenticator : Authenticator {

    private const val LOGIN_URL = "https://moodle.scnu.edu.cn/my/"
    private const val LOGIN_TIMEOUT_MS = 300_000.0

    override fun authenticate(channel: String): Result<String> {
        val playwright = Playwright.create()
        return try {
            val browser = playwright.chromium().launch(
                BrowserType.LaunchOptions().apply {
                    this.channel = channel
                    headless = false
                }
            )
            try {
                val context = browser.newContext()
                val page = context.newPage()

                page.navigate(LOGIN_URL)
                page.getByRole(
                    AriaRole.MENUITEM,
                    Page.GetByRoleOptions().setName("我的课程")
                ).waitFor(Locator.WaitForOptions().setTimeout(LOGIN_TIMEOUT_MS))

                Result.success(context.storageState())
            } finally {
                runCatching { browser.close() }
            }
        } catch (e: TimeoutError) {
            Result.failure(SessionException.LoginTimeoutException())
        } catch (e: TargetClosedError) {
            Result.failure(SessionException.LoginCanceledException())
        } catch (e: Exception) {
            Result.failure(SessionException.UnknownPlaywrightException(cause = e))
        } finally {
            runCatching { playwright.close() }
        }
    }
}