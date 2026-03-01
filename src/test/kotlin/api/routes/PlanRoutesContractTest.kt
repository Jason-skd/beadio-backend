package api.routes

import api.PlanExceptionResponse
import api.PlanExceptionType
import api.PlanGeneralResponse
import api.UnsupportedSiteExceptionType
import api.UnsupportedSiteResponse
import domain.InvalidStateException
import domain.SupportedSite
import infrastructure.fetcher.FetchedCourse
import io.ktor.client.request.*
import io.ktor.client.statement.*
import io.ktor.http.*
import io.ktor.serialization.kotlinx.json.*
import io.ktor.server.plugins.contentnegotiation.*
import io.ktor.server.testing.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import service.plan.PlanCreationException
import service.plan.PlanCreationManager
import service.plan.PlanCreationManagerFactory
import service.plan.PlanCreationState
import service.plan.SitePlanCreationException
import util.sessionsCheck.SessionsNotReadyException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Contract tests for Plan Routes
 *
 * Tests verify the HTTP API contract:
 * - Correct status codes
 * - Correct response body structure
 * - Proper exception handling
 */
class PlanRoutesContractTest {

    private val json = Json {
        prettyPrint = true
        isLenient = true
        ignoreUnknownKeys = true
    }

    // region GWT 1: 创建 Manager — 成功

    @Test
    fun `POST plans_new returns 200 with Processing state when creation succeeds`() = testApplication {
        val factory = FakePlanCreationManagerFactory()
        configureTestApplication(factory)

        val response = client.post("/plans/new") {
            contentType(ContentType.Application.Json)
            setBody("""{"sites": ["liru"]}""")
        }

        assertEquals(HttpStatusCode.OK, response.status)
        val body = json.decodeFromString<PlanGeneralResponse.Processing>(response.bodyAsText())
        assertEquals("已初始化", body.message)
    }

    // endregion

    // region GWT 2: 创建 Manager — 已存在

    @Test
    fun `POST plans_new returns 409 when manager already exists`() = testApplication {
        val factory = FakePlanCreationManagerFactory().apply {
            createBehavior = { Result.failure(PlanCreationException.ManagerAlreadyExistsException()) }
        }
        configureTestApplication(factory)

        val response = client.post("/plans/new") {
            contentType(ContentType.Application.Json)
            setBody("""{"sites": ["liru"]}""")
        }

        assertEquals(HttpStatusCode.Conflict, response.status)
        val body = json.decodeFromString<PlanExceptionResponse>(response.bodyAsText())
        assertEquals(PlanExceptionType.MANAGER_ALREADY_EXISTS, body.exceptionType)
    }

    // endregion

    // region GWT 3: 创建 Manager — Session 未就绪

    @Test
    fun `POST plans_new returns 409 when sessions not ready`() = testApplication {
        val factory = FakePlanCreationManagerFactory().apply {
            createBehavior = {
                Result.failure(SessionsNotReadyException(listOf(SupportedSite.Liru)))
            }
        }
        configureTestApplication(factory)

        val response = client.post("/plans/new") {
            contentType(ContentType.Application.Json)
            setBody("""{"sites": ["liru"]}""")
        }

        assertEquals(HttpStatusCode.Conflict, response.status)
        val body = json.decodeFromString<PlanExceptionResponse>(response.bodyAsText())
        assertEquals(PlanExceptionType.SESSIONS_NOT_READY, body.exceptionType)
    }

    // endregion

    // region GWT 4: 创建 Manager — 不支持的网站

    @Test
    fun `POST plans_new returns 400 for unsupported site`() = testApplication {
        val factory = FakePlanCreationManagerFactory()
        configureTestApplication(factory)

        val response = client.post("/plans/new") {
            contentType(ContentType.Application.Json)
            setBody("""{"sites": ["unknown"]}""")
        }

        assertEquals(HttpStatusCode.BadRequest, response.status)
        val body = json.decodeFromString<UnsupportedSiteResponse>(response.bodyAsText())
        assertEquals(UnsupportedSiteExceptionType.UNSUPPORTED_SITE, body.exceptionType)
    }

    // endregion

    // region GWT 5: 获取状态 — Processing

    @Test
    fun `GET plans_new returns 200 with Processing state`() = testApplication {
        val factory = FakePlanCreationManagerFactory().apply {
            getStateBehavior = { Result.success(PlanCreationState.FetchingCourses(listOf(SupportedSite.Liru), 2)) }
        }
        configureTestApplication(factory)

        val response = client.get("/plans/new")

        assertEquals(HttpStatusCode.OK, response.status)
        val body = json.decodeFromString<PlanGeneralResponse.Processing>(response.bodyAsText())
        assertEquals("正在收集课程 (1/2)", body.message)
    }

    // endregion

    // region GWT 6: 获取状态 — Ready with courses

    @Test
    fun `GET plans_new returns 200 with Ready state and courses data`() = testApplication {
        val courses: Map<SupportedSite, List<FetchedCourse>> = mapOf(
            SupportedSite.Liru to listOf(
                FetchedCourse("Course 1", "http://example.com/1"),
                FetchedCourse("Course 2", "http://example.com/2")
            )
        )
        val factory = FakePlanCreationManagerFactory().apply {
            getStateBehavior = { Result.success(PlanCreationState.AwaitingCourseSelection(courses)) }
        }
        configureTestApplication(factory)

        val response = client.get("/plans/new")

        assertEquals(HttpStatusCode.OK, response.status)
        val body = json.decodeFromString<PlanGeneralResponse.Ready>(response.bodyAsText())
        assertEquals("等待课程选择", body.message)
        // Parse the data as JSON to check courses structure
        val jsonBody = Json.parseToJsonElement(response.bodyAsText()).jsonObject
        val data = jsonBody["data"]!!.jsonObject
        assertEquals(2, data["Liru"]!!.jsonArray.size)
    }

    // endregion

    // region GWT 7: 获取状态 — Ready with planName (Completed)

    @Test
    fun `GET plans_new returns 200 with Ready state and planName when completed`() = testApplication {
        val factory = FakePlanCreationManagerFactory().apply {
            getStateBehavior = { Result.success(PlanCreationState.Completed("my-plan")) }
        }
        configureTestApplication(factory)

        val response = client.get("/plans/new")

        assertEquals(HttpStatusCode.OK, response.status)
        val body = json.decodeFromString<PlanGeneralResponse.Ready>(response.bodyAsText())
        assertEquals("已完成", body.message)
        val jsonBody = Json.parseToJsonElement(response.bodyAsText()).jsonObject
        assertEquals("my-plan", jsonBody["data"]!!.jsonPrimitive.content)
    }

    // endregion

    // region GWT 8: 获取状态 — Failed

    @Test
    fun `GET plans_new returns 200 with Failed state`() = testApplication {
        val factory = FakePlanCreationManagerFactory().apply {
            getStateBehavior = {
                Result.success(PlanCreationState.Failed(RuntimeException("Something went wrong")))
            }
        }
        configureTestApplication(factory)

        val response = client.get("/plans/new")

        assertEquals(HttpStatusCode.OK, response.status)
        val body = json.decodeFromString<PlanGeneralResponse.Failed>(response.bodyAsText())
        assertEquals("Something went wrong", body.message)
    }

    // endregion

    // region GWT 9: 获取状态 — Manager 不存在

    @Test
    fun `GET plans_new returns 404 when manager not found`() = testApplication {
        val factory = FakePlanCreationManagerFactory().apply {
            getStateBehavior = { Result.failure(PlanCreationException.ManagerNotFoundException()) }
        }
        configureTestApplication(factory)

        val response = client.get("/plans/new")

        assertEquals(HttpStatusCode.NotFound, response.status)
        val body = json.decodeFromString<PlanExceptionResponse>(response.bodyAsText())
        assertEquals(PlanExceptionType.MANAGER_NOT_FOUND, body.exceptionType)
    }

    // endregion

    // region GWT 10: 收集课程 — 成功

    @Test
    fun `POST plans_new_courses returns 200 with Processing state`() = testApplication {
        val manager = FakePlanCreationManager().apply {
            setState(PlanCreationState.FetchingCourses(emptyList(), 1))
        }
        val factory = FakePlanCreationManagerFactory().apply {
            getManagerBehavior = { Result.success(manager) }
        }
        configureTestApplication(factory)

        val response = client.post("/plans/new/courses")

        assertEquals(HttpStatusCode.OK, response.status)
        val body = json.decodeFromString<PlanGeneralResponse.Processing>(response.bodyAsText())
        assertEquals("正在收集课程 (0/1)", body.message)
    }

    // endregion

    // region GWT 11: 收集课程 — 状态不正确

    @Test
    fun `POST plans_new_courses returns 409 when state is invalid`() = testApplication {
        val manager = FakePlanCreationManager().apply {
            fetchAllCoursesBehavior = {
                Result.failure(InvalidStateException("Idle", "AwaitingCourseSelection"))
            }
        }
        val factory = FakePlanCreationManagerFactory().apply {
            getManagerBehavior = { Result.success(manager) }
        }
        configureTestApplication(factory)

        val response = client.post("/plans/new/courses")

        assertEquals(HttpStatusCode.Conflict, response.status)
        val body = json.decodeFromString<PlanExceptionResponse>(response.bodyAsText())
        assertEquals(PlanExceptionType.INVALID_STATE, body.exceptionType)
    }

    // endregion

    // region GWT 12: 收集课程 — Manager 不存在

    @Test
    fun `POST plans_new_courses returns 404 when manager not found`() = testApplication {
        val factory = FakePlanCreationManagerFactory().apply {
            getManagerBehavior = { Result.failure(PlanCreationException.ManagerNotFoundException()) }
        }
        configureTestApplication(factory)

        val response = client.post("/plans/new/courses")

        assertEquals(HttpStatusCode.NotFound, response.status)
        val body = json.decodeFromString<PlanExceptionResponse>(response.bodyAsText())
        assertEquals(PlanExceptionType.MANAGER_NOT_FOUND, body.exceptionType)
    }

    // endregion

    // region GWT 13: 收集视频 — 成功

    @Test
    fun `POST plans_new_videos returns 200 with Processing state`() = testApplication {
        val manager = FakePlanCreationManager().apply {
            setState(PlanCreationState.FetchingVideos(mapOf(SupportedSite.Liru to Pair(0, 3))))
        }
        val factory = FakePlanCreationManagerFactory().apply {
            getManagerBehavior = { Result.success(manager) }
        }
        configureTestApplication(factory)

        val response = client.post("/plans/new/videos") {
            contentType(ContentType.Application.Json)
            setBody("""{"selection": {"liru": [0, 1, 2]}}""")
        }

        assertEquals(HttpStatusCode.OK, response.status)
        val body = json.decodeFromString<PlanGeneralResponse.Processing>(response.bodyAsText())
        assertEquals("正在收集视频 (0/3)", body.message)
    }

    // endregion

    // region GWT 14: 收集视频 — 索引越界

    @Test
    fun `POST plans_new_videos returns 400 when index out of bounds`() = testApplication {
        val manager = FakePlanCreationManager().apply {
            fetchVideosBehavior = {
                Result.failure(SitePlanCreationException.IndexOutOfBoundsException(10, 3))
            }
        }
        val factory = FakePlanCreationManagerFactory().apply {
            getManagerBehavior = { Result.success(manager) }
        }
        configureTestApplication(factory)

        val response = client.post("/plans/new/videos") {
            contentType(ContentType.Application.Json)
            setBody("""{"selection": {"liru": [10]}}""")
        }

        assertEquals(HttpStatusCode.BadRequest, response.status)
        val body = json.decodeFromString<PlanExceptionResponse>(response.bodyAsText())
        assertEquals(PlanExceptionType.INDEX_OUT_OF_BOUNDS, body.exceptionType)
    }

    // endregion

    // region GWT 15: 收集视频 — Manager 不存在

    @Test
    fun `POST plans_new_videos returns 404 when manager not found`() = testApplication {
        val factory = FakePlanCreationManagerFactory().apply {
            getManagerBehavior = { Result.failure(PlanCreationException.ManagerNotFoundException()) }
        }
        configureTestApplication(factory)

        val response = client.post("/plans/new/videos") {
            contentType(ContentType.Application.Json)
            setBody("""{"selection": {"liru": [0]}}""")
        }

        assertEquals(HttpStatusCode.NotFound, response.status)
        val body = json.decodeFromString<PlanExceptionResponse>(response.bodyAsText())
        assertEquals(PlanExceptionType.MANAGER_NOT_FOUND, body.exceptionType)
    }

    // endregion

    // region GWT 16: 保存计划 — 成功

    @Test
    fun `PUT plans_new returns 200 with Ready state when save succeeds`() = testApplication {
        val manager = FakePlanCreationManager().apply {
            setState(PlanCreationState.Completed("my-plan"))
        }
        val factory = FakePlanCreationManagerFactory().apply {
            getManagerBehavior = { Result.success(manager) }
        }
        configureTestApplication(factory)

        val response = client.put("/plans/new") {
            contentType(ContentType.Application.Json)
            setBody("""{"planName": "my-plan"}""")
        }

        assertEquals(HttpStatusCode.OK, response.status)
        val body = json.decodeFromString<PlanGeneralResponse.Ready>(response.bodyAsText())
        assertEquals("已完成", body.message)
        val jsonBody = Json.parseToJsonElement(response.bodyAsText()).jsonObject
        assertEquals("my-plan", jsonBody["data"]!!.jsonPrimitive.content)
    }

    // endregion

    // region GWT 17: 保存计划 — 保存失败

    @Test
    fun `PUT plans_new returns 500 when save fails`() = testApplication {
        val manager = FakePlanCreationManager().apply {
            savePlanBehavior = {
                Result.failure(PlanCreationException.PlanSaveFailedException(it, RuntimeException("IO Error")))
            }
        }
        val factory = FakePlanCreationManagerFactory().apply {
            getManagerBehavior = { Result.success(manager) }
        }
        configureTestApplication(factory)

        val response = client.put("/plans/new") {
            contentType(ContentType.Application.Json)
            setBody("""{"planName": "my-plan"}""")
        }

        assertEquals(HttpStatusCode.InternalServerError, response.status)
        val body = json.decodeFromString<PlanExceptionResponse>(response.bodyAsText())
        assertEquals(PlanExceptionType.PLAN_SAVE_FAILED, body.exceptionType)
    }

    // endregion

    // region GWT 18: 保存计划 — Manager 不存在

    @Test
    fun `PUT plans_new returns 404 when manager not found`() = testApplication {
        val factory = FakePlanCreationManagerFactory().apply {
            getManagerBehavior = { Result.failure(PlanCreationException.ManagerNotFoundException()) }
        }
        configureTestApplication(factory)

        val response = client.put("/plans/new") {
            contentType(ContentType.Application.Json)
            setBody("""{"planName": "my-plan"}""")
        }

        assertEquals(HttpStatusCode.NotFound, response.status)
        val body = json.decodeFromString<PlanExceptionResponse>(response.bodyAsText())
        assertEquals(PlanExceptionType.MANAGER_NOT_FOUND, body.exceptionType)
    }

    // endregion

    // region GWT 19: 关闭 — 成功

    @Test
    fun `DELETE plans_new returns 200`() = testApplication {
        val factory = FakePlanCreationManagerFactory()
        configureTestApplication(factory)

        val response = client.delete("/plans/new")

        assertEquals(HttpStatusCode.OK, response.status)
        assertTrue(factory.closed)
    }

    // endregion

    // region GWT 20: 关闭 — 幂等（Manager 不存在时也返回 200）

    @Test
    fun `DELETE plans_new returns 200 even when manager not exists`() = testApplication {
        val factory = FakePlanCreationManagerFactory().apply {
            getManagerBehavior = { Result.failure(PlanCreationException.ManagerNotFoundException()) }
        }
        configureTestApplication(factory)

        val response = client.delete("/plans/new")

        assertEquals(HttpStatusCode.OK, response.status)
        assertTrue(factory.closed)
    }

    // endregion

    // region Test utilities

    private fun ApplicationTestBuilder.configureTestApplication(factory: PlanCreationManagerFactory) {
        install(ContentNegotiation) {
            json(json)
        }
        routing {
            planRoutes(factory)
        }
    }

    // endregion
}

// region Fake implementations

/**
 * Fake PlanCreationManagerFactory for testing route behavior
 */
private class FakePlanCreationManagerFactory : PlanCreationManagerFactory {

    var createBehavior: (List<SupportedSite>) -> Result<PlanCreationManager> = {
        Result.success(FakePlanCreationManager())
    }
    var getManagerBehavior: () -> Result<PlanCreationManager> = { Result.success(FakePlanCreationManager()) }
    var getStateBehavior: () -> Result<PlanCreationState> = {
        Result.success(PlanCreationState.Idle(listOf(SupportedSite.Liru)))
    }

    var closed = false
        private set

    override fun create(sites: List<SupportedSite>): Result<PlanCreationManager> = createBehavior(sites)

    override fun getManager(): Result<PlanCreationManager> = getManagerBehavior()

    override fun getState(): Result<PlanCreationState> = getStateBehavior()

    override suspend fun close() {
        closed = true
    }
}

/**
 * Fake PlanCreationManager for testing route behavior
 */
private class FakePlanCreationManager : PlanCreationManager {

    private val _state = MutableStateFlow<PlanCreationState>(PlanCreationState.Idle(listOf(SupportedSite.Liru)))
    override val state: StateFlow<PlanCreationState> = _state

    var fetchAllCoursesBehavior: () -> Result<Unit> = { Result.success(Unit) }
    var fetchVideosBehavior: (Map<SupportedSite, List<Int>>) -> Result<Unit> = { Result.success(Unit) }
    var savePlanBehavior: (String) -> Result<Unit> = { Result.success(Unit) }

    fun setState(newState: PlanCreationState) {
        _state.value = newState
    }

    override fun fetchAllCourses(): Result<Unit> = fetchAllCoursesBehavior()

    override fun fetchVideos(selection: Map<SupportedSite, List<Int>>): Result<Unit> = fetchVideosBehavior(selection)

    override fun savePlan(planName: String): Result<Unit> = savePlanBehavior(planName)

    override suspend fun close() {}
}

// endregion
