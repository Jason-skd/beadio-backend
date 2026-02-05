package infrastructure.fetcher

import com.microsoft.playwright.Locator
import com.microsoft.playwright.Page
import com.microsoft.playwright.options.AriaRole
import com.microsoft.playwright.options.WaitForSelectorState

class LiruCourseFetcher : CourseFetcher {
    companion object {
        const val COURSE_PAGE_URL = "https://moodle.scnu.edu.cn/my/"
    }

    override suspend fun fetch(page: Page, siteName: String): Result<List<FetchedCourse>> = runCatching {
        page.navigate(COURSE_PAGE_URL)

        // 打开"我的课程"下拉菜单
        page.getByRole(
            AriaRole.MENUITEM,
            Page.GetByRoleOptions().setName("我的课程")
        ).click()

        val dropDownMenu = page.locator("div.dropdown-menu.show")
        dropDownMenu.waitFor()

        // 学期触发器: href="javascript:void(0)" 且无 title 属性 (区别于课程链接)
        val semesterTrigger = dropDownMenu.locator("a.dropdown-item[href='javascript:void(0)']:not([title])").first()
        val semesterItemsContainer = dropDownMenu.locator(".semesterItems")

        // 点击学期文本, 打开学期选择列表
        semesterTrigger.click()
        semesterItemsContainer.waitFor()

        val semesterCount = semesterItemsContainer.locator("a.semester-item").count()

        // 使用 url 作为 key 去重
        val collectedUrls = mutableSetOf<String>()
        val allCourses = mutableListOf<FetchedCourse>()

        // 遍历所有学期
        for (i in 0 until semesterCount) {
            // 如果不是第一次, 需要重新打开学期列表
            if (i > 0) {
                semesterTrigger.click()
                semesterItemsContainer.waitFor()
            }

            // 选择第 i 个学期 (每次重新获取, 因为 DOM 刷新)
            semesterItemsContainer.locator("a.semester-item").nth(i).click()

            // 等待学期列表消失 (表示已切换到课程视图)
            semesterItemsContainer.waitFor(Locator.WaitForOptions().setState(WaitForSelectorState.HIDDEN))

            // 收集该学期的课程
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
