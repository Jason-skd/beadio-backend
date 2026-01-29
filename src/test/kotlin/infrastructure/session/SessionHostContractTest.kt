package infrastructure.session

import com.microsoft.playwright.Page
import infrastructure.session.SessionException.AuthenticationFailedException
import infrastructure.session.SessionException.UnknownPlaywrightException
import kotlinx.coroutines.*
import java.lang.reflect.Proxy
import kotlin.test.*

class SessionHostContractTest {

    private lateinit var sessionHost: FakeSessionHost

    @BeforeTest
    fun setUp() {
        sessionHost = FakeSessionHost(authenticated = true)
    }

    @AfterTest
    fun tearDown() {
        sessionHost.close()
    }

    // region isAuthenticated

    @Test
    fun `isAuthenticated returns success when session is valid`() {
        val result = sessionHost.isAuthenticated()

        assertTrue(result.isSuccess)
    }

    @Test
    fun `isAuthenticated returns failure with AuthenticationFailedException when token expired`() {
        sessionHost = FakeSessionHost(authenticated = false)

        val result = sessionHost.isAuthenticated()

        assertTrue(result.isFailure)
        assertIs<AuthenticationFailedException>(result.exceptionOrNull())
    }

    @Test
    fun `isAuthenticated returns failure with UnknownPlaywrightException on unexpected error`() {
        val cause = RuntimeException("browser crashed")
        sessionHost = FakeSessionHost(unexpectedError = cause)

        val result = sessionHost.isAuthenticated()

        assertTrue(result.isFailure)
        val exception = assertIs<UnknownPlaywrightException>(result.exceptionOrNull())
        assertSame(cause, exception.cause)
    }

    // endregion

    // region newPage

    @Test
    fun `newPage returns success with Page when navigation succeeds`() {
        val result = sessionHost.newPage("https://example.com")

        assertTrue(result.isSuccess)
        assertNotNull(result.getOrNull())
    }

    @Test
    fun `newPage returns failure with SessionException when navigation fails`() {
        sessionHost = FakeSessionHost(navigationError = RuntimeException("timeout"))

        val result = sessionHost.newPage("https://example.com")

        assertTrue(result.isFailure)
        assertIs<UnknownPlaywrightException>(result.exceptionOrNull())
    }

    // endregion

    // region dispatcher

    @Test
    fun `dispatcher serializes concurrent operations`() = runBlocking {
        val executionOrder = mutableListOf<Int>()

        val jobs = (1..5).map { index ->
            launch(sessionHost.dispatcher) {
                Thread.sleep(10) // 模拟 Playwright 阻塞调用
                executionOrder.add(index)
            }
        }
        jobs.joinAll()

        assertEquals(listOf(1, 2, 3, 4, 5), executionOrder)
    }

    @Test
    fun `dispatcher limits parallelism to one`() = runBlocking {
        var concurrency = 0
        var maxConcurrency = 0

        val jobs = (1..5).map {
            launch(sessionHost.dispatcher) {
                concurrency++
                maxConcurrency = maxOf(maxConcurrency, concurrency)
                Thread.sleep(10) // 模拟 Playwright 阻塞调用
                concurrency--
            }
        }
        jobs.joinAll()

        assertEquals(1, maxConcurrency, "Dispatcher should never run more than 1 coroutine concurrently")
    }

    // endregion

    // region close

    @Test
    fun `close releases resources`() {
        sessionHost.close()

        assertTrue(sessionHost.closed)
    }

    @Test
    fun `close is idempotent`() {
        sessionHost.close()
        sessionHost.close()

        assertEquals(1, sessionHost.closeCount)
    }

    // endregion
}

private class FakeSessionHost(
    private val authenticated: Boolean = true,
    private val unexpectedError: Throwable? = null,
    private val navigationError: Throwable? = null,
) : SessionHost {

    override val dispatcher: CoroutineDispatcher = Dispatchers.IO.limitedParallelism(1)

    var closed = false
        private set
    var closeCount = 0
        private set

    override fun newPage(url: String): Result<Page> {
        if (navigationError != null) {
            return Result.failure(UnknownPlaywrightException(cause = navigationError))
        }
        return Result.success(stubPage())
    }

    override fun isAuthenticated(): Result<Unit> {
        if (unexpectedError != null) {
            return Result.failure(UnknownPlaywrightException(cause = unexpectedError))
        }
        return if (authenticated) {
            Result.success(Unit)
        } else {
            Result.failure(AuthenticationFailedException())
        }
    }

    override fun close() {
        if (closed) return
        closed = true
        closeCount++
    }

    private fun stubPage(): Page = Proxy.newProxyInstance(
        Page::class.java.classLoader,
        arrayOf(Page::class.java)
    ) { _, _, _ -> null } as Page
}