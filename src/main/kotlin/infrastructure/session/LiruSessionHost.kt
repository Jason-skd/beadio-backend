package infrastructure.session

import com.microsoft.playwright.Locator
import com.microsoft.playwright.Page
import com.microsoft.playwright.TimeoutError
import com.microsoft.playwright.options.AriaRole

class LiruSessionHost(
    token: String,
    browserConfig: BrowserConfig
) : AbstractSessionHost(token, browserConfig) {

    override fun isAuthenticated(): Result<Unit> {
        return try {
            val page = newPage("https://moodle.scnu.edu.cn/my/")
                .getOrElse { return Result.failure(it) }
            page.getByRole(
                AriaRole.MENUITEM,
                Page.GetByRoleOptions().setName("我的课程")
            ).waitFor(Locator.WaitForOptions().setTimeout(5_000.0))
            Result.success(Unit)
        } catch (_: TimeoutError) {
            Result.failure(SessionException.AuthenticationFailedException())
        } catch (e: Exception) {
            Result.failure(SessionException.UnknownPlaywrightException(cause = e))
        }
    }
}