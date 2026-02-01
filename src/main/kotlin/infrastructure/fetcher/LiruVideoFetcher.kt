package infrastructure.fetcher

import com.microsoft.playwright.Locator
import com.microsoft.playwright.Page
import com.microsoft.playwright.options.AriaRole
import com.microsoft.playwright.options.WaitForSelectorState
import domain.Video

class LiruVideoFetcher : VideoFetcher {
    override suspend fun fetch(coursePage: Page, courseName: String): Result<List<Video>> = runCatching {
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
        throw FetcherException.VideoFetchFailedException(courseName, it)
    }
}
