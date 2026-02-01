package infrastructure.fetcher

import com.microsoft.playwright.Page
import com.microsoft.playwright.options.AriaRole

class LiruCourseFetcher : CourseFetcher {
    override suspend fun fetch(page: Page, siteName: String): Result<List<FetchedCourse>> = runCatching {
        page.getByRole(
            AriaRole.MENUITEM,
            Page.GetByRoleOptions().setName("我的课程")
        ).click()

        // 以下语义复杂, 使用locator直接定位, 可能导致代码脆弱, 注意维护
        val dropDownMenu = page.locator("div.dropdown-menu.show")
        dropDownMenu.waitFor()

        val courseLinks = dropDownMenu.locator("a[href*='courses/view.php?id=']")
        val count = courseLinks.count()

        (0 until count).map { i ->
            val link = courseLinks.nth(i)
            FetchedCourse(
                name = link.getAttribute("title") ?: link.textContent().trim(),
                url = link.getAttribute("href") ?: ""
            )
        }
    }.recoverCatching {
        throw FetcherException.CourseFetchFailedException(siteName, it)
    }
}
