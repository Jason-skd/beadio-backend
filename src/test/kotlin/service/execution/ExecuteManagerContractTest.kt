package service.execution

import domain.*
import infrastructure.investigator.VideoInvestigator
import infrastructure.persistent.PlanFile
import infrastructure.player.VideoPlayer
import infrastructure.session.SessionHost
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import service.session.SessionState
import service.session.SessionsManager
import kotlin.test.*

/**
 * ExecuteManager 和 ExecuteManagerFactory 契约测试
 */
class ExecuteManagerContractTest {

    private val createdManagers = mutableListOf<ExecuteManager>()
    private val createdFactories = mutableListOf<ExecuteManagerFactory>()

    @AfterTest
    fun cleanup() {
        createdManagers.forEach { it.close() }
        createdManagers.clear()
        createdFactories.forEach { it.close() }
        createdFactories.clear()
    }

    // region GWT-EM1: Factory create 验证

    @Test
    fun `GWT-EM1a Factory create returns success when sessions are ready`() {
        val plan = Plan(
            name = "test-plan",
            sites = mapOf(
                "Liru" to mapOf(
                    "Math" to Course(
                        name = "Math",
                        url = "url1",
                        videos = mapOf(
                            "Lesson1" to Video("Lesson1", "v1", finished = false)
                        )
                    )
                )
            )
        )
        val factory = createFactory(
            sessionsReady = mapOf("Liru" to SessionState.Ready(TestExecutionSessionHost()))
        )

        val result = factory.create(plan)

        assertTrue(result.isSuccess)
    }

    @Test
    fun `GWT-EM1b Factory create returns failure when all videos are finished`() {
        val plan = Plan(
            name = "test-plan",
            sites = mapOf(
                "Liru" to mapOf(
                    "Math" to Course(
                        name = "Math",
                        url = "url1",
                        videos = mapOf(
                            "Lesson1" to Video("Lesson1", "v1", finished = true)
                        )
                    )
                )
            )
        )
        val factory = createFactory(
            sessionsReady = mapOf("Liru" to SessionState.Ready(TestExecutionSessionHost()))
        )

        val result = factory.create(plan)

        assertTrue(result.isFailure)
        assertIs<ExecutionException.AllVideosFinishedException>(result.exceptionOrNull())
    }

    @Test
    fun `GWT-EM1c Factory create returns failure when manager already exists`() {
        val plan = Plan(
            name = "test-plan",
            sites = mapOf(
                "Liru" to mapOf(
                    "Math" to Course(
                        name = "Math",
                        url = "url1",
                        videos = mapOf(
                            "Lesson1" to Video("Lesson1", "v1", finished = false)
                        )
                    )
                )
            )
        )
        val factory = createFactory(
            sessionsReady = mapOf("Liru" to SessionState.Ready(TestExecutionSessionHost()))
        )

        factory.create(plan)
        val result = factory.create(plan)

        assertTrue(result.isFailure)
        assertIs<ExecutionException.ManagerAlreadyExistsException>(result.exceptionOrNull())
    }

    // endregion

    // region GWT-EM2: ExecuteManager 状态转换

    @Test
    fun `GWT-EM2 manager starts in Idle and transitions to Executing then Completed`() {
        runBlocking {
            val plan = Plan(
                name = "test-plan",
                sites = mapOf(
                    "Liru" to mapOf(
                        "Math" to Course(
                            name = "Math",
                            url = "url1",
                            videos = mapOf(
                                "Lesson1" to Video("Lesson1", "v1", finished = false)
                            )
                        )
                    )
                )
            )
            val factory = createFactory(
                sessionsReady = mapOf("Liru" to SessionState.Ready(TestExecutionSessionHost())),
                siteExecutorSuccess = true
            )

            val manager = factory.create(plan).getOrThrow()
            createdManagers.add(manager)

            assertEquals(ExecutionState.Idle, manager.state.value)

            manager.start()
            waitForState<ExecutionState.Completed>(manager)

            assertIs<ExecutionState.Completed>(manager.state.value)
        }
    }

    // endregion

    // region GWT-EM3: 多网站并行

    @Test
    fun `GWT-EM3 manager executes multiple sites in parallel`() {
        runBlocking {
            val plan = Plan(
                name = "test-plan",
                sites = mapOf(
                    "Liru" to mapOf(
                        "Math" to Course(
                            name = "Math",
                            url = "url1",
                            videos = mapOf(
                                "Lesson1" to Video("Lesson1", "v1", finished = false)
                            )
                        )
                    ),
                    "Liru2" to mapOf(
                        "Science" to Course(
                            name = "Science",
                            url = "url2",
                            videos = mapOf(
                                "Lesson2" to Video("Lesson2", "v2", finished = false)
                            )
                        )
                    )
                )
            )
            val factory = createFactory(
                sessionsReady = mapOf(
                    "Liru" to SessionState.Ready(TestExecutionSessionHost()),
                    "Liru2" to SessionState.Ready(TestExecutionSessionHost())
                ),
                siteExecutorSuccess = true
            )

            val manager = factory.create(plan).getOrThrow()
            createdManagers.add(manager)

            manager.start()
            waitForState<ExecutionState.Completed>(manager)

            assertIs<ExecutionState.Completed>(manager.state.value)
        }
    }

    // endregion

    // region GWT-EM4: Factory getState

    @Test
    fun `GWT-EM4a Factory getState returns current state when manager exists`() {
        val plan = Plan(
            name = "test-plan",
            sites = mapOf(
                "Liru" to mapOf(
                    "Math" to Course(
                        name = "Math",
                        url = "url1",
                        videos = mapOf(
                            "Lesson1" to Video("Lesson1", "v1", finished = false)
                        )
                    )
                )
            )
        )
        val factory = createFactory(
            sessionsReady = mapOf("Liru" to SessionState.Ready(TestExecutionSessionHost()))
        )

        factory.create(plan)
        val result = factory.getState()

        assertTrue(result.isSuccess)
        assertEquals(ExecutionState.Idle, result.getOrNull())
    }

    @Test
    fun `GWT-EM4b Factory getState returns failure when manager does not exist`() {
        val factory = createFactory()

        val result = factory.getState()

        assertTrue(result.isFailure)
        assertIs<ExecutionException.ManagerNotFoundException>(result.exceptionOrNull())
    }

    // endregion

    // region 异常 displayName

    @Test
    fun `AllVideosFinishedException has correct displayName`() {
        val exception = ExecutionException.AllVideosFinishedException()
        assertTrue(exception.displayName.isNotEmpty())
    }

    @Test
    fun `ManagerAlreadyExistsException has correct displayName`() {
        val exception = ExecutionException.ManagerAlreadyExistsException()
        assertTrue(exception.displayName.isNotEmpty())
    }

    @Test
    fun `ManagerNotFoundException has correct displayName`() {
        val exception = ExecutionException.ManagerNotFoundException()
        assertTrue(exception.displayName.isNotEmpty())
    }

    @Test
    fun `SiteExecutionFailedException has correct displayName`() {
        val exception = ExecutionException.SiteExecutionFailedException(
            "Liru",
            RuntimeException("error")
        )
        assertTrue(exception.displayName.contains("Liru"))
    }

    // endregion

    // region helper methods

    private fun createFactory(
        sessionsReady: Map<String, SessionState> = emptyMap(),
        siteExecutorSuccess: Boolean = true
    ): ExecuteManagerFactory {
        val factory = ExecuteManagerFactoryImpl(
            sessionsManager = TestSessionsManager(sessionsReady),
            siteExecutorFactory = { _, _, _, _ -> TestSiteExecutor(siteExecutorSuccess) },
            planFileFactory = { TestPlanFile() }
        )
        createdFactories.add(factory)
        return factory
    }

    private suspend inline fun <reified T : ExecutionState> waitForState(
        manager: ExecuteManager,
        timeoutMs: Long = 5000
    ) {
        withTimeout(timeoutMs) {
            manager.state.first { it is T }
        }
    }

    // endregion
}

// region Fake Implementations

private class TestSessionsManager(
    private val sessionsReady: Map<String, SessionState>
) : SessionsManager {
    private val testHost = TestExecutionSessionHost()

    override fun create(site: SupportedSite): Result<Unit> = Result.success(Unit)
    override fun getState(site: SupportedSite): Result<SessionState> {
        return sessionsReady[site.name]?.let { Result.success(it) }
            ?: Result.failure(RuntimeException("Session not found"))
    }
    override fun retry(site: SupportedSite): Result<Unit> = Result.success(Unit)
    override fun getSessionHost(site: SupportedSite): Result<SessionHost> {
        return Result.success(testHost)
    }
    override fun close() {
        testHost.close()
    }
}

private class TestExecutionSessionHost : SessionHost {
    override val dispatcher = kotlinx.coroutines.Dispatchers.Default
    override fun newPage(url: String?): Result<com.microsoft.playwright.Page> {
        return Result.success(
            java.lang.reflect.Proxy.newProxyInstance(
                com.microsoft.playwright.Page::class.java.classLoader,
                arrayOf(com.microsoft.playwright.Page::class.java)
            ) { _, _, _ -> null } as com.microsoft.playwright.Page
        )
    }
    override fun isAuthenticated(): Result<Unit> = Result.success(Unit)
    override fun close() {}
}

private class TestSiteExecutor(
    private val shouldSucceed: Boolean
) : SiteExecutor {
    private val _state = MutableStateFlow<SiteExecutionState>(SiteExecutionState.Idle)
    override val state: StateFlow<SiteExecutionState> = _state

    override fun start(): Result<Unit> {
        kotlinx.coroutines.GlobalScope.launch(kotlinx.coroutines.Dispatchers.Default) {
            kotlinx.coroutines.delay(50)
            if (shouldSucceed) {
                _state.value = SiteExecutionState.Completed(total = 1, siteWatched = 0, siteDuration = 0)
            } else {
                _state.value = SiteExecutionState.Failed(
                    displayName = "Failed",
                    exception = RuntimeException("execution failed")
                )
            }
        }
        return Result.success(Unit)
    }

    override fun close() {}
}

private class TestPlanFile : PlanFile {
    private var plan: Plan? = null

    override fun read(): Result<Plan> {
        return plan?.let { Result.success(it) }
            ?: Result.failure(RuntimeException("Plan not found"))
    }

    override fun create(entity: Plan): Result<Unit> {
        plan = entity
        return Result.success(Unit)
    }

    override fun hasEntity(): Boolean = plan != null

    override fun delete(): Result<Unit> {
        plan = null
        return Result.success(Unit)
    }

    override fun update(transform: (Plan) -> Plan): Result<Unit> {
        val currentPlan = plan ?: return Result.failure(RuntimeException("Plan not found"))
        plan = transform(currentPlan)
        return Result.success(Unit)
    }
}

// endregion
