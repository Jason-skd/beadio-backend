package infrastructure.session

import com.microsoft.playwright.Page
import kotlinx.coroutines.CoroutineDispatcher

interface SessionHost : AutoCloseable {
    val dispatcher: CoroutineDispatcher
    fun newPage(url: String): Result<Page>
    fun isAuthenticated(): Result<Unit>
}