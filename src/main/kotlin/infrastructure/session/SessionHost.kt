package infrastructure.session

import com.microsoft.playwright.Page
import kotlinx.coroutines.CoroutineDispatcher

interface SessionHost : AutoCloseable {
    val dispatcher: CoroutineDispatcher

    /**
     * 创建新页面
     * @param url 可选的初始 URL，若为 null 则返回未导航的空白页面
     */
    fun newPage(url: String? = null): Result<Page>

    fun isAuthenticated(): Result<Unit>
}