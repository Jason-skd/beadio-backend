package com.github.jason_skd.infrastructure.session.impl

import com.github.jason_skd.infrastructure.session.BrowserConfig
import com.github.jason_skd.infrastructure.session.SessionException
import com.microsoft.playwright.Locator
import com.microsoft.playwright.Page
import com.microsoft.playwright.Playwright
import com.microsoft.playwright.TimeoutError
import com.microsoft.playwright.options.AriaRole

class LiruSessionHost(playwright: Playwright, token: String, browserConfig: BrowserConfig) :
    AbstractSessionHost(playwright, token, browserConfig) {

    override fun isAuthenticated(): Result<Unit> {
        return try {
            val homePage = newPage("https://moodle.scnu.edu.cn/my/")
            homePage.getByRole(
                AriaRole.MENUITEM,
                Page.GetByRoleOptions().setName("我的课程")
            )
                .waitFor(Locator.WaitForOptions().setTimeout(5_000.0))
            Result.success(Unit)
        } catch (_: TimeoutError) {
            Result.failure(SessionException.AuthenticationFailedException())
        } catch (e: Exception) {
            Result.failure(SessionException.UnknownPlaywrightException(cause = e))
        }
    }
}