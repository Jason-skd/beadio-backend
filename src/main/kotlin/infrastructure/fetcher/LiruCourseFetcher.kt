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

        // 学期标题元素: href="javascript:void(0)" 的 dropdown-item
        val semesterLinks = dropDownMenu.locator("a.dropdown-item[href='javascript:void(0)']")
        val semesterCount = semesterLinks.count()

        // 使用 url 作为 key 去重
        val collectedUrls = mutableSetOf<String>()
        val allCourses = mutableListOf<FetchedCourse>()

        // 从第一个学期开始, 依次点击每个学期并收集课程
        for (i in 0 until semesterCount) {
            semesterLinks.nth(i).click()

            val courseLinks = dropDownMenu.locator("a[href*='course/view.php?id=']")
            val courseCount = courseLinks.count()

            for (j in 0 until courseCount) {
                val link = courseLinks.nth(j)
                val url = link.getAttribute("href") ?: ""
                if (url.isNotEmpty() && url !in collectedUrls) {
                    collectedUrls.add(url)
                    allCourses.add(
                        FetchedCourse(
                            name = link.getAttribute("title") ?: link.textContent().trim(),
                            url = url
                        )
                    )
                }
            }
        }

        allCourses
    }.recoverCatching {
        throw FetcherException.CourseFetchFailedException(siteName, it)
    }
}
