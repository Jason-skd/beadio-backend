package infrastructure.fetcher

import com.microsoft.playwright.Page

fun interface CourseFetcher {
    /**
     * 获取课程列表
     * @param page 未进行导航的页面
     */
    suspend fun fetch(page: Page, siteName: String): Result<List<FetchedCourse>>
}
