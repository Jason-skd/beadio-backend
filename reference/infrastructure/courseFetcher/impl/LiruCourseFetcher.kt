package com.github.jason_skd.infrastructure.courseFetcher.impl

import com.github.jason_skd.infrastructure.courseFetcher.CourseFetcher
import com.github.jason_skd.infrastructure.courseFetcher.FetchedCourse
import com.github.jason_skd.service.setPlan.PlanException
import com.microsoft.playwright.Page
import com.microsoft.playwright.options.AriaRole

class LiruCourseFetcher : CourseFetcher {
    override fun fetch(page: Page): Result<List<FetchedCourse>> = runCatching {
        val courses = mutableListOf<FetchedCourse>()

        page.getByRole(
            AriaRole.MENUITEM,
            Page.GetByRoleOptions().setName("我的课程")
        ).click()

        // 以下语义复杂, 使用locator直接定位, 可能导致代码脆弱, 注意维护
        val dropDownMenu = page.locator("div.dropdown-menu.show")
        dropDownMenu.waitFor()

        val courseLinks = dropDownMenu.locator("a[href*='courses/view.php?id=']")
        val count = courseLinks.count()

        (0 until count).forEach { i ->
            val link = courseLinks.nth(i)
            FetchedCourse(
                name = link.getAttribute("title") ?: link.textContent().trim(),
                url = link.getAttribute("href") ?: ""
            )
        }

        courses
    }.recoverCatching {
        throw PlanException.PlaywrightException("Failed to fetch courses from Liru", it)
    }
}