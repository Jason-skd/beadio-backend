package api.routes

import api.ExecutionExceptionResponse
import api.ExecutionExceptionType
import api.ExecutionGeneralResponse
import domain.Course
import domain.InvalidStateException
import domain.Plan
import domain.SupportedSite
import domain.Video
import io.ktor.client.request.*
import io.ktor.client.statement.*
import io.ktor.http.*
import io.ktor.serialization.kotlinx.json.*
import io.ktor.server.plugins.contentnegotiation.*
import io.ktor.server.testing.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.json.Json
import service.execution.ExecuteManager
import service.execution.ExecuteManagerFactory
import service.execution.ExecutionException
import service.execution.ExecutionState
import service.execution.SiteExecutionState
import service.plan.PlanNotFoundException
import service.plan.PlansManager
import util.sessionsCheck.SessionsNotReadyException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * Contract tests for Execution Routes
 *
 * Tests verify the HTTP API contract:
 * - Correct status codes
 * - Correct response body structure
 * - Proper exception handling
 */
class ExecutionRoutesContractTest {

    private val json = Json {
        prettyPrint = true
        isLenient = true
        ignoreUnknownKeys = true
    }

    // region GWT 1: 创建并启动 Manager — 成功

    @Test
    fun `POST execution returns 200 with Processing state when creation and start succeed`() = testApplication {
        val manager = FakeExecuteManager().apply {
            setState(ExecutionState.Idle)
        }
        val factory = FakeExecuteManagerFactory().apply {
            createBehavior = { Result.success(manager) }
        }
        val plansManager = FakeExecutionPlansManager()
        configureTestApplication(factory, plansManager)

        val response = client.post("/execution") {
            contentType(ContentType.Application.Json)
            setBody("""{"planName": "test-plan"}""")
        }

        assertEquals(HttpStatusCode.OK, response.status)
        val body = json.decodeFromString<ExecutionGeneralResponse.Processing>(response.bodyAsText())
        assertEquals("空闲", body.message)
    }

    // endregion

    // region GWT 2: 创建 Manager — Plan 不存在

    @Test
    fun `POST execution returns 404 when plan not found`() = testApplication {
        val factory = FakeExecuteManagerFactory()
        val plansManager = FakeExecutionPlansManager().apply {
            getPlanBehavior = { Result.failure(PlanNotFoundException(it)) }
        }
        configureTestApplication(factory, plansManager)

        val response = client.post("/execution") {
            contentType(ContentType.Application.Json)
            setBody("""{"planName": "nonexistent"}""")
        }

        assertEquals(HttpStatusCode.NotFound, response.status)
        val body = json.decodeFromString<ExecutionExceptionResponse>(response.bodyAsText())
        assertEquals(ExecutionExceptionType.PLAN_NOT_FOUND, body.exceptionType)
    }

    // endregion

    // region GWT 3: 创建 Manager — 所有视频已完成

    @Test
    fun `POST execution returns 409 when all videos finished`() = testApplication {
        val factory = FakeExecuteManagerFactory().apply {
            createBehavior = { Result.failure(ExecutionException.AllVideosFinishedException()) }
        }
        val plansManager = FakeExecutionPlansManager()
        configureTestApplication(factory, plansManager)

        val response = client.post("/execution") {
            contentType(ContentType.Application.Json)
            setBody("""{"planName": "test-plan"}""")
        }

        assertEquals(HttpStatusCode.Conflict, response.status)
        val body = json.decodeFromString<ExecutionExceptionResponse>(response.bodyAsText())
        assertEquals(ExecutionExceptionType.ALL_VIDEOS_FINISHED, body.exceptionType)
    }

    // endregion

    // region GWT 4: 创建 Manager — Manager 已存在

    @Test
    fun `POST execution returns 409 when manager already exists`() = testApplication {
        val factory = FakeExecuteManagerFactory().apply {
            createBehavior = { Result.failure(ExecutionException.ManagerAlreadyExistsException()) }
        }
        val plansManager = FakeExecutionPlansManager()
        configureTestApplication(factory, plansManager)

        val response = client.post("/execution") {
            contentType(ContentType.Application.Json)
            setBody("""{"planName": "test-plan"}""")
        }

        assertEquals(HttpStatusCode.Conflict, response.status)
        val body = json.decodeFromString<ExecutionExceptionResponse>(response.bodyAsText())
        assertEquals(ExecutionExceptionType.MANAGER_ALREADY_EXISTS, body.exceptionType)
    }

    // endregion

    // region GWT 5: 创建 Manager — Sessions 未就绪

    @Test
    fun `POST execution returns 409 when sessions not ready`() = testApplication {
        val factory = FakeExecuteManagerFactory().apply {
            createBehavior = {
                Result.failure(SessionsNotReadyException(listOf(SupportedSite.Liru)))
            }
        }
        val plansManager = FakeExecutionPlansManager()
        configureTestApplication(factory, plansManager)

        val response = client.post("/execution") {
            contentType(ContentType.Application.Json)
            setBody("""{"planName": "test-plan"}""")
        }

        assertEquals(HttpStatusCode.Conflict, response.status)
        val body = json.decodeFromString<ExecutionExceptionResponse>(response.bodyAsText())
        assertEquals(ExecutionExceptionType.SESSIONS_NOT_READY, body.exceptionType)
    }

    // endregion

    // region GWT 6: 自动启动 Manager — 无效状态

    @Test
    fun `POST execution returns 409 when auto-start fails with invalid state`() = testApplication {
        val manager = FakeExecuteManager().apply {
            startBehavior = { Result.failure(InvalidStateException("Idle", "Executing")) }
        }
        val factory = FakeExecuteManagerFactory().apply {
            createBehavior = { Result.success(manager) }
        }
        val plansManager = FakeExecutionPlansManager()
        configureTestApplication(factory, plansManager)

        val response = client.post("/execution") {
            contentType(ContentType.Application.Json)
            setBody("""{"planName": "test-plan"}""")
        }

        assertEquals(HttpStatusCode.Conflict, response.status)
        val body = json.decodeFromString<ExecutionExceptionResponse>(response.bodyAsText())
        assertEquals(ExecutionExceptionType.INVALID_STATE, body.exceptionType)
    }

    // endregion

    // region GWT 7: 获取状态 — Idle

    @Test
    fun `GET execution returns 200 with Idle state`() = testApplication {
        val factory = FakeExecuteManagerFactory().apply {
            getStateBehavior = { Result.success(ExecutionState.Idle) }
        }
        val plansManager = FakeExecutionPlansManager()
        configureTestApplication(factory, plansManager)

        val response = client.get("/execution")

        assertEquals(HttpStatusCode.OK, response.status)
        val body = json.decodeFromString<ExecutionGeneralResponse.Processing>(response.bodyAsText())
        assertEquals("空闲", body.message)
    }

    // endregion

    // region GWT 8: 获取状态 — Executing

    @Test
    fun `GET execution returns 200 with Executing state`() = testApplication {
        val siteStates = mapOf(
            "liru" to SiteExecutionState.Executing(
                currentVideoName = "video1",
                currentVideoWatched = 30,
                currentVideoDuration = 600,
                completed = 2,
                total = 5,
                siteWatched = 1230,
                siteDuration = 3000
            )
        )
        val factory = FakeExecuteManagerFactory().apply {
            getStateBehavior = { Result.success(ExecutionState.Executing(siteStates)) }
        }
        val plansManager = FakeExecutionPlansManager()
        configureTestApplication(factory, plansManager)

        val response = client.get("/execution")

        assertEquals(HttpStatusCode.OK, response.status)
        val body = json.decodeFromString<ExecutionGeneralResponse.Processing>(response.bodyAsText())
        assertTrue(body.message.contains("正在执行播放任务"))
        assertTrue(body.message.contains("liru"))
        assertTrue(body.message.contains("video1"))

        // Verify structured data
        val data = body.data
        assertNotNull(data)
        assertEquals(1230, data.planProgress.watched)
        assertEquals(3000, data.planProgress.duration)

        val liru = data.sites["liru"]
        assertNotNull(liru)
        assertEquals(1230, liru.siteProgress.watched)
        assertEquals(3000, liru.siteProgress.duration)

        val currentVideo = liru.currentVideo
        assertNotNull(currentVideo)
        assertEquals("video1", currentVideo.name)
        assertEquals(30, currentVideo.watched)
        assertEquals(600, currentVideo.duration)
    }

    // endregion

    // region GWT 9: 获取状态 — Completed

    @Test
    fun `GET execution returns 200 with Completed state`() = testApplication {
        val factory = FakeExecuteManagerFactory().apply {
            getStateBehavior = { Result.success(ExecutionState.Completed) }
        }
        val plansManager = FakeExecutionPlansManager()
        configureTestApplication(factory, plansManager)

        val response = client.get("/execution")

        assertEquals(HttpStatusCode.OK, response.status)
        val body = json.decodeFromString<ExecutionGeneralResponse.Ready>(response.bodyAsText())
        assertEquals("播放完成", body.message)
    }

    // endregion

    // region GWT 10: 获取状态 — Failed

    @Test
    fun `GET execution returns 200 with Failed state`() = testApplication {
        val exception = ExecutionException.PlanSaveFailedException(RuntimeException("IO Error"))
        val factory = FakeExecuteManagerFactory().apply {
            getStateBehavior = { Result.success(ExecutionState.Failed(exception)) }
        }
        val plansManager = FakeExecutionPlansManager()
        configureTestApplication(factory, plansManager)

        val response = client.get("/execution")

        assertEquals(HttpStatusCode.OK, response.status)
        val body = json.decodeFromString<ExecutionGeneralResponse.Failed>(response.bodyAsText())
        assertTrue(body.message.contains("保存计划失败"))
    }

    // endregion

    // region GWT 11: 获取状态 — Manager 不存在

    @Test
    fun `GET execution returns 404 when manager not found`() = testApplication {
        val factory = FakeExecuteManagerFactory().apply {
            getStateBehavior = { Result.failure(ExecutionException.ManagerNotFoundException()) }
        }
        val plansManager = FakeExecutionPlansManager()
        configureTestApplication(factory, plansManager)

        val response = client.get("/execution")

        assertEquals(HttpStatusCode.NotFound, response.status)
        val body = json.decodeFromString<ExecutionExceptionResponse>(response.bodyAsText())
        assertEquals(ExecutionExceptionType.MANAGER_NOT_FOUND, body.exceptionType)
    }

    // endregion

    // region GWT 12: 关闭 Manager — 成功

    @Test
    fun `DELETE execution returns 200`() = testApplication {
        val factory = FakeExecuteManagerFactory()
        val plansManager = FakeExecutionPlansManager()
        configureTestApplication(factory, plansManager)

        val response = client.delete("/execution")

        assertEquals(HttpStatusCode.OK, response.status)
        assertTrue(factory.closed)
    }

    // endregion

    // region GWT 13: 关闭 Manager — 幂等

    @Test
    fun `DELETE execution returns 200 even when manager not exists`() = testApplication {
        val factory = FakeExecuteManagerFactory().apply {
            getManagerBehavior = { null }
        }
        val plansManager = FakeExecutionPlansManager()
        configureTestApplication(factory, plansManager)

        val response = client.delete("/execution")

        assertEquals(HttpStatusCode.OK, response.status)
        assertTrue(factory.closed)
    }

    // endregion

    // region GWT 14: Site Execution Failed

    @Test
    fun `POST execution returns 500 when site execution fails`() = testApplication {
        val manager = FakeExecuteManager().apply {
            startBehavior = {
                Result.failure(ExecutionException.SiteExecutionFailedException("liru", RuntimeException("playback error")))
            }
        }
        val factory = FakeExecuteManagerFactory().apply {
            createBehavior = { Result.success(manager) }
        }
        val plansManager = FakeExecutionPlansManager()
        configureTestApplication(factory, plansManager)

        val response = client.post("/execution") {
            contentType(ContentType.Application.Json)
            setBody("""{"planName": "test-plan"}""")
        }

        assertEquals(HttpStatusCode.InternalServerError, response.status)
        val body = json.decodeFromString<ExecutionExceptionResponse>(response.bodyAsText())
        assertEquals(ExecutionExceptionType.SITE_EXECUTION_FAILED, body.exceptionType)
        assertTrue(body.data?.contains("liru") == true)
    }

    // endregion

    // region Test utilities

    private fun ApplicationTestBuilder.configureTestApplication(
        factory: ExecuteManagerFactory,
        plansManager: PlansManager
    ) {
        install(ContentNegotiation) {
            json(json)
        }
        routing {
            executionRoutes(factory, plansManager)
        }
    }

    // endregion
}

// region Fake implementations

/**
 * Fake ExecuteManagerFactory for testing route behavior
 */
private class FakeExecuteManagerFactory : ExecuteManagerFactory {

    var createBehavior: (Plan) -> Result<ExecuteManager> = {
        Result.success(FakeExecuteManager())
    }
    var getManagerBehavior: () -> ExecuteManager? = { FakeExecuteManager() }
    var getStateBehavior: () -> Result<ExecutionState> = {
        Result.success(ExecutionState.Idle)
    }

    var closed = false
        private set

    override fun create(plan: Plan): Result<ExecuteManager> = createBehavior(plan)

    override fun getManager(): ExecuteManager? = getManagerBehavior()

    override fun getState(): Result<ExecutionState> = getStateBehavior()

    override fun close() {
        closed = true
    }
}

/**
 * Fake ExecuteManager for testing route behavior
 */
private class FakeExecuteManager : ExecuteManager {

    private val _state = MutableStateFlow<ExecutionState>(ExecutionState.Idle)
    override val state: StateFlow<ExecutionState> = _state

    var startBehavior: () -> Result<Unit> = { Result.success(Unit) }

    fun setState(newState: ExecutionState) {
        _state.value = newState
    }

    override fun start(): Result<Unit> = startBehavior()

    override fun close() {}
}

/**
 * Fake PlansManager for testing route behavior
 */
private class FakeExecutionPlansManager : PlansManager {

    var getPlanBehavior: (String) -> Result<Plan> = { planName ->
        Result.success(
            Plan(
                name = planName,
                sites = mapOf(
                    "liru" to mapOf(
                        "course1" to Course(
                            name = "course1",
                            url = "http://example.com/course1",
                            videos = mapOf(
                                "video1" to Video(
                                    name = "video1",
                                    url = "http://example.com/video1",
                                    finished = false,
                                    duration = null,
                                    watched = null
                                )
                            )
                        )
                    )
                )
            )
        )
    }

    override fun getAllPlanNames(): List<String> = emptyList()

    override fun getPlan(name: String): Result<Plan> = getPlanBehavior(name)

    override fun deletePlan(name: String): Result<Unit> = Result.success(Unit)
}

// endregion
