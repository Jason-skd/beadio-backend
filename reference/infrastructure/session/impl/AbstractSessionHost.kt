package com.github.jason_skd.infrastructure.session.impl

import com.github.jason_skd.infrastructure.session.BrowserConfig
import com.github.jason_skd.infrastructure.session.SessionHost
import com.microsoft.playwright.Browser
import com.microsoft.playwright.Page
import com.microsoft.playwright.Playwright

abstract class AbstractSessionHost(playwright: Playwright, token: String, browserConfig: BrowserConfig) : SessionHost {
    private val browser = playwright.chromium().launch(
        com.microsoft.playwright.BrowserType.LaunchOptions().apply {
            channel = browserConfig.channel
            headless = browserConfig.headless
        }
    )
    private val context = browser.newContext(Browser.NewContextOptions().setStorageState(token))

    override fun newPage(url: String): Page {
        return context.newPage().apply {
            navigate(url)
        }
    }

    override fun close() {
        runCatching {
            browser.close()
        }
    }

    abstract override fun isAuthenticated(): Result<Unit>
}