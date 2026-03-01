package api.routes

import api.InvestigationExceptionResponse
import api.InvestigationExceptionType
import api.InvestigationGeneralResponse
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
import service.investigation.InvestigateManager
import service.investigation.InvestigateManagerFactory
import service.investigation.InvestigationException
import service.investigation.InvestigationState
import service.plan.PlanNotFoundException
import service.plan.PlansManager
import util.sessionsCheck.SessionsNotReadyException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Contract tests for Investigation Routes
 *
 * Tests verify the HTTP API contract:
 * - Correct status codes
 * - Correct response body structure
 * - Proper exception handling
 */
class InvestigationRoutesContractTest {

    private val json = Json {
        prettyPrint = true
        isLenient = true
        ignoreUnknownKeys = true
    }

    // region GWT 1: 创建并启动 Manager — 成功

    @Test
    fun `POST investigations returns 200 with Processing state when creation and start succeed`() = testApplication {
        val manager = FakeInvestigateManager().apply {
            setState(InvestigationState.Idle)
        }
        val factory = FakeInvestigateManagerFactory().apply {
            createBehavior = { Result.success(manager) }
        }
        val plansManager = FakePlansManager()
        configureTestApplication(factory, plansManager)

        val response = client.post("/investigation") {
            contentType(ContentType.Application.Json)
            setBody("""{"planName": "test-plan"}""")
        }

        assertEquals(HttpStatusCode.OK, response.status)
        val body = json.decodeFromString<InvestigationGeneralResponse.Processing>(response.bodyAsText())
        assertEquals("空闲", body.message)
    }

    // endregion

    // region GWT 2: 创建 Manager — Plan 不存在

    @Test
    fun `POST investigations returns 404 when plan not found`() = testApplication {
        val factory = FakeInvestigateManagerFactory()
        val plansManager = FakePlansManager().apply {
            getPlanBehavior = { Result.failure(PlanNotFoundException(it)) }
        }
        configureTestApplication(factory, plansManager)

        val response = client.post("/investigation") {
            contentType(ContentType.Application.Json)
            setBody("""{"planName": "nonexistent"}""")
        }

        assertEquals(HttpStatusCode.NotFound, response.status)
        val body = json.decodeFromString<InvestigationExceptionResponse>(response.bodyAsText())
        assertEquals(InvestigationExceptionType.PLAN_NOT_FOUND, body.exceptionType)
    }

    // endregion

    // region GWT 3: 创建 Manager — 所有视频已收集

    @Test
    fun `POST investigations returns 409 when all videos collected`() = testApplication {
        val factory = FakeInvestigateManagerFactory().apply {
            createBehavior = { Result.failure(InvestigationException.AllVideosCollectedException()) }
        }
        val plansManager = FakePlansManager()
        configureTestApplication(factory, plansManager)

        val response = client.post("/investigation") {
            contentType(ContentType.Application.Json)
            setBody("""{"planName": "test-plan"}""")
        }

        assertEquals(HttpStatusCode.Conflict, response.status)
        val body = json.decodeFromString<InvestigationExceptionResponse>(response.bodyAsText())
        assertEquals(InvestigationExceptionType.ALL_VIDEOS_COLLECTED, body.exceptionType)
    }

    // endregion

    // region GWT 4: 创建 Manager — Manager 已存在

    @Test
    fun `POST investigations returns 409 when manager already exists`() = testApplication {
        val factory = FakeInvestigateManagerFactory().apply {
            createBehavior = { Result.failure(InvestigationException.ManagerAlreadyExistsException()) }
        }
        val plansManager = FakePlansManager()
        configureTestApplication(factory, plansManager)

        val response = client.post("/investigation") {
            contentType(ContentType.Application.Json)
            setBody("""{"planName": "test-plan"}""")
        }

        assertEquals(HttpStatusCode.Conflict, response.status)
        val body = json.decodeFromString<InvestigationExceptionResponse>(response.bodyAsText())
        assertEquals(InvestigationExceptionType.MANAGER_ALREADY_EXISTS, body.exceptionType)
    }

    // endregion

    // region GWT 5: 创建 Manager — Sessions 未就绪

    @Test
    fun `POST investigations returns 409 when sessions not ready`() = testApplication {
        val factory = FakeInvestigateManagerFactory().apply {
            createBehavior = {
                Result.failure(SessionsNotReadyException(listOf(SupportedSite.Liru)))
            }
        }
        val plansManager = FakePlansManager()
        configureTestApplication(factory, plansManager)

        val response = client.post("/investigation") {
            contentType(ContentType.Application.Json)
            setBody("""{"planName": "test-plan"}""")
        }

        assertEquals(HttpStatusCode.Conflict, response.status)
        val body = json.decodeFromString<InvestigationExceptionResponse>(response.bodyAsText())
        assertEquals(InvestigationExceptionType.SESSIONS_NOT_READY, body.exceptionType)
    }

    // endregion

    // region GWT 6: 自动启动 Manager — 无效状态

    @Test
    fun `POST investigations returns 409 when auto-start fails with invalid state`() = testApplication {
        val manager = FakeInvestigateManager().apply {
            startBehavior = { Result.failure(InvalidStateException("Idle", "Investigating")) }
        }
        val factory = FakeInvestigateManagerFactory().apply {
            createBehavior = { Result.success(manager) }
        }
        val plansManager = FakePlansManager()
        configureTestApplication(factory, plansManager)

        val response = client.post("/investigation") {
            contentType(ContentType.Application.Json)
            setBody("""{"planName": "test-plan"}""")
        }

        assertEquals(HttpStatusCode.Conflict, response.status)
        val body = json.decodeFromString<InvestigationExceptionResponse>(response.bodyAsText())
        assertEquals(InvestigationExceptionType.INVALID_STATE, body.exceptionType)
    }

    // endregion

    // region GWT 7: 获取状态 — Idle

    @Test
    fun `GET investigations returns 200 with Idle state`() = testApplication {
        val factory = FakeInvestigateManagerFactory().apply {
            getStateBehavior = { Result.success(InvestigationState.Idle) }
        }
        val plansManager = FakePlansManager()
        configureTestApplication(factory, plansManager)

        val response = client.get("/investigation")

        assertEquals(HttpStatusCode.OK, response.status)
        val body = json.decodeFromString<InvestigationGeneralResponse.Processing>(response.bodyAsText())
        assertEquals("空闲", body.message)
    }

    // endregion

    // region GWT 8: 获取状态 — Investigating

    @Test
    fun `GET investigations returns 200 with Investigating state`() = testApplication {
        val factory = FakeInvestigateManagerFactory().apply {
            getStateBehavior = { Result.success(InvestigationState.Investigating(5, 10)) }
        }
        val plansManager = FakePlansManager()
        configureTestApplication(factory, plansManager)

        val response = client.get("/investigation")

        assertEquals(HttpStatusCode.OK, response.status)
        val body = json.decodeFromString<InvestigationGeneralResponse.Processing>(response.bodyAsText())
        assertEquals("正在收集视频信息 (5/10)", body.message)
    }

    // endregion

    // region GWT 9: 获取状态 — Completed

    @Test
    fun `GET investigations returns 200 with Completed state`() = testApplication {
        val factory = FakeInvestigateManagerFactory().apply {
            getStateBehavior = { Result.success(InvestigationState.Completed) }
        }
        val plansManager = FakePlansManager()
        configureTestApplication(factory, plansManager)

        val response = client.get("/investigation")

        assertEquals(HttpStatusCode.OK, response.status)
        val body = json.decodeFromString<InvestigationGeneralResponse.Ready>(response.bodyAsText())
        assertEquals("收集完成", body.message)
    }

    // endregion

    // region GWT 10: 获取状态 — Failed

    @Test
    fun `GET investigations returns 200 with Failed state`() = testApplication {
        val exception = InvestigationException.PlanSaveFailedException(RuntimeException("IO Error"))
        val factory = FakeInvestigateManagerFactory().apply {
            getStateBehavior = { Result.success(InvestigationState.Failed(exception)) }
        }
        val plansManager = FakePlansManager()
        configureTestApplication(factory, plansManager)

        val response = client.get("/investigation")

        assertEquals(HttpStatusCode.OK, response.status)
        val body = json.decodeFromString<InvestigationGeneralResponse.Failed>(response.bodyAsText())
        assertTrue(body.message.contains("保存计划失败"))
    }

    // endregion

    // region GWT 11: 获取状态 — Manager 不存在

    @Test
    fun `GET investigations returns 404 when manager not found`() = testApplication {
        val factory = FakeInvestigateManagerFactory().apply {
            getStateBehavior = { Result.failure(InvestigationException.ManagerNotFoundException()) }
        }
        val plansManager = FakePlansManager()
        configureTestApplication(factory, plansManager)

        val response = client.get("/investigation")

        assertEquals(HttpStatusCode.NotFound, response.status)
        val body = json.decodeFromString<InvestigationExceptionResponse>(response.bodyAsText())
        assertEquals(InvestigationExceptionType.MANAGER_NOT_FOUND, body.exceptionType)
    }

    // endregion

    // region GWT 12: 关闭 Manager — 成功

    @Test
    fun `DELETE investigations returns 200`() = testApplication {
        val factory = FakeInvestigateManagerFactory()
        val plansManager = FakePlansManager()
        configureTestApplication(factory, plansManager)

        val response = client.delete("/investigation")

        assertEquals(HttpStatusCode.OK, response.status)
        assertTrue(factory.closed)
    }

    // endregion

    // region GWT 13: 关闭 Manager — 幂等

    @Test
    fun `DELETE investigations returns 200 even when manager not exists`() = testApplication {
        val factory = FakeInvestigateManagerFactory().apply {
            getManagerBehavior = { Result.failure(InvestigationException.ManagerNotFoundException()) }
        }
        val plansManager = FakePlansManager()
        configureTestApplication(factory, plansManager)

        val response = client.delete("/investigation")

        assertEquals(HttpStatusCode.OK, response.status)
        assertTrue(factory.closed)
    }

    // endregion

    // region Test utilities

    private fun ApplicationTestBuilder.configureTestApplication(
        factory: InvestigateManagerFactory,
        plansManager: PlansManager
    ) {
        install(ContentNegotiation) {
            json(json)
        }
        routing {
            investigationRoutes(factory, plansManager)
        }
    }

    // endregion
}

// region Fake implementations

/**
 * Fake InvestigateManagerFactory for testing route behavior
 */
private class FakeInvestigateManagerFactory : InvestigateManagerFactory {

    var createBehavior: (Plan) -> Result<InvestigateManager> = {
        Result.success(FakeInvestigateManager())
    }
    var getManagerBehavior: () -> Result<InvestigateManager> = { Result.success(FakeInvestigateManager()) }
    var getStateBehavior: () -> Result<InvestigationState> = {
        Result.success(InvestigationState.Idle)
    }

    var closed = false
        private set

    override fun create(plan: Plan): Result<InvestigateManager> = createBehavior(plan)

    override fun getManager(): Result<InvestigateManager> = getManagerBehavior()

    override fun getState(): Result<InvestigationState> = getStateBehavior()

    override suspend fun close() {
        closed = true
    }
}

/**
 * Fake InvestigateManager for testing route behavior
 */
private class FakeInvestigateManager : InvestigateManager {

    private val _state = MutableStateFlow<InvestigationState>(InvestigationState.Idle)
    override val state: StateFlow<InvestigationState> = _state

    var startBehavior: () -> Result<Unit> = { Result.success(Unit) }

    fun setState(newState: InvestigationState) {
        _state.value = newState
    }

    override fun start(): Result<Unit> = startBehavior()

    override suspend fun close() {}
}

/**
 * Fake PlansManager for testing route behavior
 */
private class FakePlansManager : PlansManager {

    var getPlanBehavior: (String) -> Result<Plan> = { planName ->
        Result.success(
            Plan(
                name = planName,
                sites = mapOf(
                    SupportedSite.Liru to mapOf(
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
