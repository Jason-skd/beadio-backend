package com.github.jason_skd.infrastructure.session.impl

import com.github.jason_skd.infrastructure.session.Authenticator
import com.github.jason_skd.infrastructure.session.SessionException
import com.microsoft.playwright.*
import com.microsoft.playwright.impl.TargetClosedError
import com.microsoft.playwright.options.AriaRole

class LiruAuthenticator(playwright: Playwright, channel: String) : Authenticator {
    private val browser = playwright.chromium().launch(
        BrowserType.LaunchOptions().apply {
            this.channel = channel
            headless = false
        }
    )
    private val context = browser.newContext()
    private val homePage = context.newPage()

    companion object {
        const val LOGIN_URL = "https://moodle.scnu.edu.cn/my/"
    }

    override fun authenticate(): Result<String> = runCatching {
        homePage.navigate(LOGIN_URL)

        homePage.getByRole(
            AriaRole.MENUITEM,
            Page.GetByRoleOptions().setName("我的课程")
        ).waitFor(Locator.WaitForOptions().setTimeout(300_000.0))
        context.storageState()
    }.recoverCatching {
        when (it) {
            is TimeoutError -> throw SessionException.LoginTimeoutException()
            is TargetClosedError -> throw SessionException.LoginCanceledException()
            else -> throw SessionException.UnknownPlaywrightException(cause = it)
        }
    }

    override fun close() {
        runCatching {
            browser.close()
        }
    }
}