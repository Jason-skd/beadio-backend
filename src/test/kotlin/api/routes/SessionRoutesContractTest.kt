package api.routes

import api.ConfigExceptionResponse
import api.ConfigExceptionType
import api.SessionExceptionResponse
import api.SessionExceptionType
import api.SessionGeneralResponse
import api.UnsupportedSiteExceptionType
import api.UnsupportedSiteResponse
import domain.SupportedSite
import infrastructure.session.SessionHost
import io.ktor.client.request.*
import io.ktor.client.statement.*
import io.ktor.http.*
import io.ktor.serialization.kotlinx.json.*
import io.ktor.server.plugins.contentnegotiation.*
import io.ktor.server.testing.*
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import service.config.ConfigException
import service.session.SessionManagerException
import service.session.SessionState
import service.session.SessionsManager
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Contract tests for Session Routes
 *
 * Tests verify the HTTP API contract:
 * - Correct status codes
 * - Correct response body structure
 * - Proper exception handling
 */
class SessionRoutesContractTest {

    private val json = Json {
        prettyPrint = true
        isLenient = true
        ignoreUnknownKeys = true
    }

    // region GWT 1: 创建 Session — 成功

    @Test
    fun `POST sessions_siteName returns 200 with Idle state when creation succeeds`() = testApplication {
        val manager = FakeSessionsManager()
        configureTestApplication(manager)

        val response = client.post("/sessions/Liru")

        assertEquals(HttpStatusCode.OK, response.status)
        val body = json.decodeFromString<SessionGeneralResponse.Processing>(response.bodyAsText())
        assertEquals("初始化Session链接中...🀄️", body.message)
    }

    // endregion

    // region GWT 2: 创建 Session — site 已存在

    @Test
    fun `POST sessions_siteName returns 409 when session already exists`() = testApplication {
        val manager = FakeSessionsManager().apply {
            createBehavior = { Result.failure(SessionManagerException.SessionAlreadyExistsException(it)) }
        }
        configureTestApplication(manager)

        val response = client.post("/sessions/Liru")

        assertEquals(HttpStatusCode.Conflict, response.status)
        val body = json.decodeFromString<SessionExceptionResponse>(response.bodyAsText())
        assertEquals(SessionExceptionType.SESSION_ALREADY_EXISTS, body.exceptionType)
    }

    // endregion

    // region GWT 3: 创建 Session — 非法 siteName

    @Test
    fun `POST sessions_siteName returns 400 for unsupported site name`() = testApplication {
        val manager = FakeSessionsManager()
        configureTestApplication(manager)

        val response = client.post("/sessions/unknown")

        assertEquals(HttpStatusCode.BadRequest, response.status)
        val body = json.decodeFromString<UnsupportedSiteResponse>(response.bodyAsText())
        assertEquals(UnsupportedSiteExceptionType.UNSUPPORTED_SITE, body.exceptionType)
    }

    // endregion

    // region GWT 4: 查询 Session 状态 — 成功

    @Test
    fun `GET sessions_siteName returns 200 with current state`() = testApplication {
        val manager = FakeSessionsManager().apply {
            getStateBehavior = { Result.success(SessionState.Authenticating) }
        }
        configureTestApplication(manager)

        val response = client.get("/sessions/Liru")

        assertEquals(HttpStatusCode.OK, response.status)
        val body = json.decodeFromString<SessionGeneralResponse.Processing>(response.bodyAsText())
        assertEquals("请在打开的浏览器中完成登录...📌", body.message)
    }

    @Test
    fun `GET sessions_siteName returns Ready response when state is Ready`() = testApplication {
        val manager = FakeSessionsManager().apply {
            getStateBehavior = { Result.success(SessionState.Ready(StubSessionHost())) }
        }
        configureTestApplication(manager)

        val response = client.get("/sessions/Liru")

        assertEquals(HttpStatusCode.OK, response.status)
        val body = json.decodeFromString<SessionGeneralResponse.Ready>(response.bodyAsText())
        assertEquals("Session已准备就绪!🎉", body.message)
    }

    @Test
    fun `GET sessions_siteName returns Failed response when state is Failed`() = testApplication {
        val manager = FakeSessionsManager().apply {
            getStateBehavior = {
                Result.success(SessionState.Failed(RuntimeException("登录超时")))
            }
        }
        configureTestApplication(manager)

        val response = client.get("/sessions/Liru")

        assertEquals(HttpStatusCode.OK, response.status)
        val body = json.decodeFromString<SessionGeneralResponse.Failed>(response.bodyAsText())
        assertEquals("登录超时", body.message)
    }

    // endregion

    // region GWT 5: 查询 Session 状态 — session 不存在

    @Test
    fun `GET sessions_siteName returns 404 when session not found`() = testApplication {
        val manager = FakeSessionsManager().apply {
            getStateBehavior = { Result.failure(SessionManagerException.SessionNotFoundException(it)) }
        }
        configureTestApplication(manager)

        val response = client.get("/sessions/Liru")

        assertEquals(HttpStatusCode.NotFound, response.status)
        val body = json.decodeFromString<SessionExceptionResponse>(response.bodyAsText())
        assertEquals(SessionExceptionType.SESSION_NOT_FOUND, body.exceptionType)
    }

    // endregion

    // region GWT 6: 重试登录 — 成功

    @Test
    fun `POST sessions_siteName_retry returns 200 with Idle state when retry succeeds`() = testApplication {
        val manager = FakeSessionsManager()
        configureTestApplication(manager)

        val response = client.post("/sessions/Liru/retry")

        assertEquals(HttpStatusCode.OK, response.status)
        val body = json.decodeFromString<SessionGeneralResponse.Processing>(response.bodyAsText())
        assertEquals("初始化Session链接中...🀄️", body.message)
    }

    // endregion

    // region GWT 7: 重试登录 — session 不存在

    @Test
    fun `POST sessions_siteName_retry returns 404 when session not found`() = testApplication {
        val manager = FakeSessionsManager().apply {
            retryBehavior = { Result.failure(SessionManagerException.SessionNotFoundException(it)) }
        }
        configureTestApplication(manager)

        val response = client.post("/sessions/Liru/retry")

        assertEquals(HttpStatusCode.NotFound, response.status)
        val body = json.decodeFromString<SessionExceptionResponse>(response.bodyAsText())
        assertEquals(SessionExceptionType.SESSION_NOT_FOUND, body.exceptionType)
    }

    // endregion

    // region GWT 8: config not found

    @Test
    fun `POST sessions_siteName returns 404 when config not found`() = testApplication {
        val manager = FakeSessionsManager().apply {
            createBehavior = { Result.failure(ConfigException.ConfigNotFoundException()) }
        }
        configureTestApplication(manager)

        val response = client.post("/sessions/Liru")

        assertEquals(HttpStatusCode.NotFound, response.status)
        val body = json.decodeFromString<ConfigExceptionResponse>(response.bodyAsText())
        assertEquals(ConfigExceptionType.CONFIG_NOT_FOUND, body.exceptionType)
    }

    @Test
    fun `POST sessions_siteName_retry returns 404 when config not found`() = testApplication {
        val manager = FakeSessionsManager().apply {
            retryBehavior = { Result.failure(ConfigException.ConfigNotFoundException()) }
        }
        configureTestApplication(manager)

        val response = client.post("/sessions/Liru/retry")

        assertEquals(HttpStatusCode.NotFound, response.status)
        val body = json.decodeFromString<ConfigExceptionResponse>(response.bodyAsText())
        assertEquals(ConfigExceptionType.CONFIG_NOT_FOUND, body.exceptionType)
    }

    // endregion

    // region GWT 9: 关闭全部 Session

    @Test
    fun `DELETE sessions returns 200`() = testApplication {
        val manager = FakeSessionsManager()
        configureTestApplication(manager)

        val response = client.delete("/sessions")

        assertEquals(HttpStatusCode.OK, response.status)
        runBlocking {
            assertTrue(manager.closed)
        }
    }

    // endregion

    // region GWT 9: 非法 siteName — 共用行为

    @Test
    fun `GET sessions_siteName returns 400 for unsupported site`() = testApplication {
        val manager = FakeSessionsManager()
        configureTestApplication(manager)

        val response = client.get("/sessions/invalid")

        assertEquals(HttpStatusCode.BadRequest, response.status)
        val body = json.decodeFromString<UnsupportedSiteResponse>(response.bodyAsText())
        assertEquals(UnsupportedSiteExceptionType.UNSUPPORTED_SITE, body.exceptionType)
    }

    @Test
    fun `POST sessions_siteName_retry returns 400 for unsupported site`() = testApplication {
        val manager = FakeSessionsManager()
        configureTestApplication(manager)

        val response = client.post("/sessions/invalid/retry")

        assertEquals(HttpStatusCode.BadRequest, response.status)
        val body = json.decodeFromString<UnsupportedSiteResponse>(response.bodyAsText())
        assertEquals(UnsupportedSiteExceptionType.UNSUPPORTED_SITE, body.exceptionType)
    }

    // endregion

    // region siteName case insensitivity

    @Test
    fun `POST sessions_siteName is case insensitive`() = testApplication {
        val manager = FakeSessionsManager()
        configureTestApplication(manager)

        val response = client.post("/sessions/liru")

        assertEquals(HttpStatusCode.OK, response.status)
    }

    @Test
    fun `GET sessions_siteName is case insensitive`() = testApplication {
        val manager = FakeSessionsManager().apply {
            getStateBehavior = { Result.success(SessionState.Idle) }
        }
        configureTestApplication(manager)

        val response = client.get("/sessions/LIRU")

        assertEquals(HttpStatusCode.OK, response.status)
    }

    // endregion

    // region Test utilities

    private fun ApplicationTestBuilder.configureTestApplication(manager: SessionsManager) {
        install(ContentNegotiation) {
            json(json)
        }
        routing {
            sessionRoutes(manager)
        }
    }

    // endregion
}

// region Fake implementations

/**
 * Fake SessionsManager for testing route behavior
 *
 * Allows configuring different behaviors via lambdas to test various scenarios.
 */
private class FakeSessionsManager : SessionsManager {

    var createBehavior: (SupportedSite) -> Result<Unit> = { Result.success(Unit) }
    var getStateBehavior: (SupportedSite) -> Result<SessionState> = { Result.success(SessionState.Idle) }
    var retryBehavior: (SupportedSite) -> Result<Unit> = { Result.success(Unit) }
    var getSessionHostBehavior: (SupportedSite) -> Result<SessionHost> = {
        Result.failure(SessionManagerException.SessionNotReadyException(it, SessionState.Idle))
    }

    var closed = false
        private set

    override suspend fun create(site: SupportedSite): Result<Unit> = createBehavior(site)

    override fun getState(site: SupportedSite): Result<SessionState> = getStateBehavior(site)

    override suspend fun retry(site: SupportedSite): Result<Unit> = retryBehavior(site)

    override fun getSessionHost(site: SupportedSite): Result<SessionHost> = getSessionHostBehavior(site)

    override suspend fun close() {
        closed = true
    }
}

/**
 * Stub SessionHost for testing
 */
private class StubSessionHost : SessionHost {
    override val dispatcher: CoroutineDispatcher = Dispatchers.IO.limitedParallelism(1)

    override fun newPage(url: String?) = Result.success(stubPage())

    override fun isAuthenticated() = Result.success(Unit)

    override fun close() {}

    private fun stubPage(): com.microsoft.playwright.Page = java.lang.reflect.Proxy.newProxyInstance(
        com.microsoft.playwright.Page::class.java.classLoader,
        arrayOf(com.microsoft.playwright.Page::class.java)
    ) { _, _, _ -> null } as com.microsoft.playwright.Page
}

// endregion
