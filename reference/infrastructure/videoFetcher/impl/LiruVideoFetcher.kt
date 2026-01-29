package com.github.jason_skd.infrastructure.videoFetcher.impl

import com.github.jason_skd.domain.Video
import com.github.jason_skd.infrastructure.videoFetcher.VideoFetcher
import com.github.jason_skd.service.setPlan.PlanException
import com.microsoft.playwright.Locator
import com.microsoft.playwright.Page
import com.microsoft.playwright.options.AriaRole
import com.microsoft.playwright.options.WaitForSelectorState

class LiruVideoFetcher : VideoFetcher {
    override fun fetch(coursePage: Page): Result<List<Video>> = runCatching {
        // 打开课程索引侧边栏
        val closeButton = coursePage.getByRole(
            AriaRole.BUTTON,
            Page.GetByRoleOptions().setName("关闭课程索引")
        )
        val openButton = coursePage.getByRole(
            AriaRole.BUTTON,
            Page.GetByRoleOptions().setName("打开课程索引")
        )

        closeButton.or(openButton)
            .first()
            .waitFor(Locator.WaitForOptions().setState(WaitForSelectorState.VISIBLE))

        if (closeButton.count() == 0) {
            openButton.click()
        }

        coursePage.getByRole(AriaRole.TREEITEM)
            .first()
            .waitFor(Locator.WaitForOptions().setState(WaitForSelectorState.VISIBLE))

        coursePage.locator("a.courseindex-link")
            .all()
            .filter { it.textContent().trim().endsWith(".mp4") }
            .map { link ->
                Video(
                    name = link.textContent().trim(),
                    url = link.getAttribute("href") ?: ""
                )
            }
    }.recoverCatching {
        throw PlanException.PlaywrightException("Failed to fetch videos from Liru courses page", it)
    }
}