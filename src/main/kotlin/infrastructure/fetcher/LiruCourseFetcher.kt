package infrastructure.fetcher

import com.microsoft.playwright.Page
import com.microsoft.playwright.options.AriaRole

class LiruCourseFetcher : CourseFetcher {
    companion object {
        const val COURSE_PAGE_URL = "https://moodle.scu.edu.cn/my/"
    }

    override suspend fun fetch(page: Page, siteName: String): Result<List<FetchedCourse>> = runCatching {
        page.navigate(COURSE_PAGE_URL)

        page.getByRole(
            AriaRole.MENUITEM,
            Page.GetByRoleOptions().setName("我的课程")
        ).click()

        // 以下语义复杂, 使用locator直接定位, 可能导致代码脆弱, 注意维护
        val dropDownMenu = page.locator("div.dropdown-menu.show")
        dropDownMenu.waitFor()

        // 点击当前学期显示, 打开学期选择列表
        val semesterTrigger = dropDownMenu.locator("a.dropdown-item[aria-current='true']")
        semesterTrigger.click()

        // 等待学期列表出现并获取学期数量
        val semesterItemsContainer = dropDownMenu.locator(".semesterItems")
        semesterItemsContainer.waitFor()
        val semesterCount = semesterItemsContainer.locator("a.semester-item").count()

        // 使用 url 作为 key 去重
        val collectedUrls = mutableSetOf<String>()
        val allCourses = mutableListOf<FetchedCourse>()

        // 从第一个学期开始, 依次点击每个学期并收集课程
        for (i in 0 until semesterCount) {
            // 每次循环都需要重新打开学期列表 (第一次已打开)
            if (i > 0) {
                semesterTrigger.click()
                semesterItemsContainer.waitFor()
            }

            // 点击第 i 个学期 (每次重新获取 locator, 因为 DOM 已刷新)
            semesterItemsContainer.locator("a.semester-item").nth(i).click()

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
