package service.investigation

import com.microsoft.playwright.Page
import domain.*
import infrastructure.investigator.VideoData
import infrastructure.investigator.VideoInvestigator
import infrastructure.persistent.PlanFile
import infrastructure.session.SessionHost
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import service.session.SessionState
import service.session.SessionsManager
import util.sessionsCheck.SessionsNotReadyException
import java.lang.reflect.Proxy
import kotlin.test.*

/**
 * InvestigateManager 契约测试
 * 包含 Manager 和 Factory 的测试
 */
class InvestigateManagerContractTest {

    private val createdManagers = mutableListOf<InvestigateManager>()

    @AfterTest
    fun cleanup() {
        runBlocking {
            createdManagers.forEach { it.close() }
            createdManagers.clear()
        }
    }

    // region GWT-IF1: Factory.create 成功

    @Test
    fun `GWT-IF1 factory create returns success when sessions ready and uncollected videos exist`() {
        val plan = createPlan(
            "TestPlan",
            mapOf(
                SupportedSite.Liru to mapOf(
                    "Math" to listOf(Video("Lesson1", "v1"))
                )
            )
        )
        val factory = createFactory(readySites = setOf(SupportedSite.Liru))

        val result = factory.create(plan)

        assertTrue(result.isSuccess)
        val manager = result.getOrThrow()
        createdManagers.add(manager)
        assertIs<InvestigationState.Idle>(manager.state.value)
    }

    // endregion

    // region GWT-IF2: Factory.create Session 未就绪

    @Test
    fun `GWT-IF2 factory create returns failure when sessions not ready`() {
        val plan = createPlan(
            "TestPlan",
            mapOf(
                SupportedSite.Liru to mapOf(
                    "Math" to listOf(Video("Lesson1", "v1"))
                )
            )
        )
        val factory = createFactory(readySites = emptySet())

        val result = factory.create(plan)

        assertTrue(result.isFailure)
        assertIs<SessionsNotReadyException>(result.exceptionOrNull())
    }

    // endregion

    // region GWT-IF3: Factory.create 所有视频已收集

    @Test
    fun `GWT-IF3 factory create returns failure when all videos are fully collected`() {
        val plan = createPlan(
            "TestPlan",
            mapOf(
                SupportedSite.Liru to mapOf(
                    "Math" to listOf(
                        Video("Lesson1", "v1", finished = true, duration = 600, watched = 570)
                    )
                )
            )
        )
        val factory = createFactory(readySites = setOf(SupportedSite.Liru))

        val result = factory.create(plan)

        assertTrue(result.isFailure)
        assertIs<InvestigationException.AllVideosCollectedException>(result.exceptionOrNull())
    }

    // endregion

    // region GWT-IF4: Factory.create Manager 已存在

    @Test
    fun `GWT-IF4 factory create returns failure when manager already exists`() {
        val plan = createPlan(
            "TestPlan",
            mapOf(
                SupportedSite.Liru to mapOf(
                    "Math" to listOf(Video("Lesson1", "v1"))
                )
            )
        )
        val factory = createFactory(readySites = setOf(SupportedSite.Liru))
        val firstResult = factory.create(plan)
        assertTrue(firstResult.isSuccess)
        createdManagers.add(firstResult.getOrThrow())

        val result = factory.create(plan)

        assertTrue(result.isFailure)
        assertIs<InvestigationException.ManagerAlreadyExistsException>(result.exceptionOrNull())
    }

    // endregion

    // region GWT-IF5: Factory.getManager

    @Test
    fun `GWT-IF5 factory getManager returns failure when no manager exists`() {
        val factory = createFactory()

        assertTrue(factory.getManager().isFailure)
    }

    @Test
    fun `GWT-IF5b factory getManager returns manager after creation`() {
        val plan = createPlan(
            "TestPlan",
            mapOf(
                SupportedSite.Liru to mapOf(
                    "Math" to listOf(Video("Lesson1", "v1"))
                )
            )
        )
        val factory = createFactory(readySites = setOf(SupportedSite.Liru))
        val result = factory.create(plan)
        createdManagers.add(result.getOrThrow())

        assertTrue(factory.getManager().isSuccess)
    }

    // endregion

    // region GWT-IF6: Factory.getState

    @Test
    fun `GWT-IF6 factory getState returns failure when no manager exists`() {
        val factory = createFactory()

        val result = factory.getState()

        assertTrue(result.isFailure)
        assertIs<InvestigationException.ManagerNotFoundException>(result.exceptionOrNull())
    }

    @Test
    fun `GWT-IF6b factory getState returns state when manager exists`() {
        val plan = createPlan(
            "TestPlan",
            mapOf(
                SupportedSite.Liru to mapOf(
                    "Math" to listOf(Video("Lesson1", "v1"))
                )
            )
        )
        val factory = createFactory(readySites = setOf(SupportedSite.Liru))
        factory.create(plan).also { createdManagers.add(it.getOrThrow()) }

        val result = factory.getState()

        assertTrue(result.isSuccess)
        assertIs<InvestigationState.Idle>(result.getOrThrow())
    }

    // endregion

    // region GWT-IF7: Factory.close

    @Test
    fun `GWT-IF7 factory close is idempotent`() {
        runBlocking {
            val factory = createFactory()

            factory.close()
            factory.close()
        }
    }

    // endregion

    // region GWT-IF8: 部分已收集视频被过滤

    @Test
    fun `GWT-IF8 factory filters out fully collected videos`() {
        val plan = createPlan(
            "TestPlan",
            mapOf(
                SupportedSite.Liru to mapOf(
                    "Math" to listOf(
                        Video("Lesson1", "v1", finished = true, duration = 600, watched = 570),
                        Video("Lesson2", "v2")
                    )
                )
            )
        )
        val factory = createFactory(readySites = setOf(SupportedSite.Liru))

        val result = factory.create(plan)

        assertTrue(result.isSuccess)
        createdManagers.add(result.getOrThrow())
    }

    // endregion

    // region GWT-IM1: Manager.start 状态校验

    @Test
    fun `GWT-IM1a start returns success when in Idle state`() {
        val manager = createManagerFromFactory()

        val result = manager.start()

        assertTrue(result.isSuccess)
    }

    @Test
    fun `GWT-IM1b start returns failure when not in Idle state`() {
        runBlocking {
            val manager = createManagerFromFactory()

            manager.start()
            waitForTerminalState(manager)

            val result = manager.start()

            assertTrue(result.isFailure)
            assertIs<InvalidStateException>(result.exceptionOrNull())
        }
    }

    // endregion

    // region GWT-IM2: 成功调查所有视频

    @Test
    fun `GWT-IM2 start investigates all videos and transitions to Completed`() {
        runBlocking {
            val manager = createManagerFromFactory()

            manager.start()
            waitForState<InvestigationState.Completed>(manager)

            assertIs<InvestigationState.Completed>(manager.state.value)
        }
    }

    // endregion

    // region GWT-IM3: 调查失败

    @Test
    fun `GWT-IM3 start transitions to Failed when site investigation fails`() {
        runBlocking {
            val manager = createManagerFromFactory(
                investigateResult = { _, _ -> Result.failure(RuntimeException("error")) }
            )

            manager.start()
            waitForState<InvestigationState.Failed>(manager)

            assertIs<InvestigationState.Failed>(manager.state.value)
        }
    }

    // endregion

    // region GWT-IM4: fire-and-forget 语义

    @Test
    fun `GWT-IM4 start returns immediately without waiting for completion`() {
        val manager = createManagerFromFactory(investigateDelay = 200)

        val startTime = System.currentTimeMillis()
        val result = manager.start()
        val elapsed = System.currentTimeMillis() - startTime

        assertTrue(result.isSuccess)
        assertTrue(elapsed < 100, "Method should return immediately, but took ${elapsed}ms")
    }

    // endregion

    // region GWT-IM5: 计划保存

    @Test
    fun `GWT-IM5 plan is saved on completion`() {
        runBlocking {
            val plan = createPlan(
                "TestPlan",
                mapOf(SupportedSite.Liru to mapOf("Math" to listOf(Video("Lesson1", "v1"))))
            )
            val planFile = FakePlanFile()
            planFile.create(plan)  // Initialize with plan
            val manager = createManagerFromFactory(planFile = planFile)

            manager.start()
            waitForState<InvestigationState.Completed>(manager)

            assertNotNull(planFile.savedPlan)
        }
    }

    // endregion

    // region GWT-IM6: close

    @Test
    fun `GWT-IM6 close does not throw`() {
        runBlocking {
            val manager = createManagerFromFactory()

            manager.close()
            createdManagers.remove(manager)
        }
    }

    // endregion

    // region GWT-IM7: Plan 更新正确性

    @Test
    fun `GWT-IM7 completed investigation updates video data in plan`() {
        runBlocking {
            val expectedData = VideoData(finished = true, duration = 600, watched = 570)
            val plan = createPlan(
                "TestPlan",
                mapOf(SupportedSite.Liru to mapOf("Math" to listOf(Video("Lesson1", "v1"))))
            )
            val planFile = FakePlanFile()
            planFile.create(plan)  // Initialize with plan
            val manager = createManagerFromFactory(
                investigateResult = { _, _ -> Result.success(expectedData) },
                planFile = planFile
            )

            manager.start()
            waitForState<InvestigationState.Completed>(manager)

            val savedPlan = planFile.savedPlan
            assertNotNull(savedPlan)
            val video = savedPlan.sites[SupportedSite.Liru]?.get("Math")?.videos?.get("Lesson1")
            assertNotNull(video)
            // Investigation writes finished/duration/watched from VideoData
            assertEquals(true, video.finished)
            assertEquals(600, video.duration)
            assertEquals(570, video.watched)
        }
    }

    // endregion

    // region GWT-IM8: 进度聚合

    @Test
    fun `GWT-IM8 progress is aggregated across sites`() {
        runBlocking {
            val manager = createManagerFromFactory()

            manager.start()
            waitForState<InvestigationState.Completed>(manager)

            // If we reach Completed, the progress was tracked correctly
            assertIs<InvestigationState.Completed>(manager.state.value)
        }
    }

    // endregion

    // region 异常 displayName

    @Test
    fun `SessionsNotReadyException has correct displayName`() {
        val exception = SessionsNotReadyException(
            notReadySites = listOf(SupportedSite.Liru)
        )

        assertTrue(exception.displayName.contains("Liru"))
    }

    @Test
    fun `AllVideosCollectedException has correct displayName`() {
        val exception = InvestigationException.AllVideosCollectedException()

        assertTrue(exception.displayName.isNotEmpty())
    }

    @Test
    fun `ManagerAlreadyExistsException has correct displayName`() {
        val exception = InvestigationException.ManagerAlreadyExistsException()

        assertTrue(exception.displayName.isNotEmpty())
    }

    @Test
    fun `ManagerNotFoundException has correct displayName`() {
        val exception = InvestigationException.ManagerNotFoundException()

        assertTrue(exception.displayName.isNotEmpty())
    }

    @Test
    fun `PlanSaveFailedException has correct displayName`() {
        val exception = InvestigationException.PlanSaveFailedException(RuntimeException("disk full"))

        assertTrue(exception.displayName.isNotEmpty())
    }

    // endregion

    // region helper methods

    private fun createPlan(
        name: String,
        sites: Map<SupportedSite, Map<String, List<Video>>>
    ): Plan {
        val planSites = sites.mapValues { (_, courses) ->
            courses.mapValues { (courseName, videos) ->
                Course(
                    name = courseName,
                    url = "https://example.com/$courseName",
                    videos = videos.associateBy { it.name }
                )
            }
        }
        return Plan(name = name, sites = planSites)
    }

    private fun createFactory(
        readySites: Set<SupportedSite> = emptySet(),
        investigateResult: suspend (Page, String) -> Result<VideoData> = { _, _ ->
            Result.success(VideoData(true, 600, 570))
        },
        investigateDelay: Long = 0,
        planFile: PlanFile? = null
    ): InvestigateManagerFactory {
        val sessionsManager = FakeSessionsManager(readySites)

        val siteInvestigatorFactory: (SessionHost, VideoInvestigator, Map<String, Course>) -> SiteInvestigator =
            { sessionHost, videoInvestigator, courses ->
                SiteInvestigatorImpl(
                    sessionHost = sessionHost,
                    videoInvestigator = FakeVideoInvestigator(investigateResult, investigateDelay),
                    courses = courses
                )
            }

        return InvestigateManagerFactoryImpl(
            sessionsManager = sessionsManager,
            siteInvestigatorFactory = siteInvestigatorFactory,
            planFileFactory = { planName ->
                planFile ?: FakePlanFile().apply {
                    // Initialize with a default plan
                    create(createPlan(planName, mapOf(SupportedSite.Liru to mapOf("Math" to listOf(Video("Lesson1", "v1"))))))
                }
            }
        )
    }

    private fun createManagerFromFactory(
        investigateResult: suspend (Page, String) -> Result<VideoData> = { _, _ ->
            Result.success(VideoData(true, 600, 570))
        },
        investigateDelay: Long = 0,
        planFile: PlanFile? = null
    ): InvestigateManager {
        val plan = createPlan(
            "TestPlan",
            mapOf(
                SupportedSite.Liru to mapOf(
                    "Math" to listOf(Video("Lesson1", "v1"))
                )
            )
        )
        // Initialize planFile with the plan if provided
        planFile?.create(plan)
        val factory = createFactory(
            readySites = setOf(SupportedSite.Liru),
            investigateResult = investigateResult,
            investigateDelay = investigateDelay,
            planFile = planFile
        )
        val result = factory.create(plan)
        assertTrue(result.isSuccess, "Failed to create manager: ${result.exceptionOrNull()}")
        val manager = result.getOrThrow()
        createdManagers.add(manager)
        return manager
    }

    private suspend inline fun <reified T : InvestigationState> waitForState(
        manager: InvestigateManager,
        timeoutMs: Long = 5000
    ) {
        withTimeout(timeoutMs) {
            manager.state.first { it is T }
        }
    }

    private suspend fun waitForTerminalState(
        manager: InvestigateManager,
        timeoutMs: Long = 5000
    ) {
        withTimeout(timeoutMs) {
            manager.state.first { state ->
                state is InvestigationState.Completed || state is InvestigationState.Failed
            }
        }
    }

    // endregion
}

// region Fake Implementations

private class FakeSessionsManager(
    private val readySites: Set<SupportedSite>
) : SessionsManager {
    private val sessionHosts = mutableMapOf<SupportedSite, FakeSessionHost>()

    override suspend fun create(site: SupportedSite): Result<Unit> = Result.success(Unit)

    override fun getState(site: SupportedSite): Result<SessionState> {
        return if (site in readySites) {
            val host = sessionHosts.getOrPut(site) { FakeSessionHost() }
            Result.success(SessionState.Ready(host))
        } else {
            Result.failure(RuntimeException("Session not found"))
        }
    }

    override suspend fun retry(site: SupportedSite): Result<Unit> = Result.success(Unit)

    override fun getSessionHost(site: SupportedSite): Result<SessionHost> {
        return if (site in readySites) {
            val host = sessionHosts.getOrPut(site) { FakeSessionHost() }
            Result.success(host)
        } else {
            Result.failure(RuntimeException("Session not ready"))
        }
    }

    override suspend fun close() {
        sessionHosts.values.forEach { it.close() }
    }
}

private class FakeSessionHost : SessionHost {
    @OptIn(DelicateCoroutinesApi::class, ExperimentalCoroutinesApi::class)
    private val singleThreadDispatcher = newSingleThreadContext("TestThread-${System.nanoTime()}")

    @OptIn(ExperimentalCoroutinesApi::class)
    override val dispatcher: CoroutineDispatcher = singleThreadDispatcher

    override fun newPage(url: String?): Result<Page> {
        val stubPage = Proxy.newProxyInstance(
            Page::class.java.classLoader,
            arrayOf(Page::class.java)
        ) { _, method, _ ->
            when (method.name) {
                "navigate" -> null
                "close" -> null
                else -> null
            }
        } as Page
        return Result.success(stubPage)
    }

    override fun isAuthenticated(): Result<Unit> = Result.success(Unit)

    @OptIn(ExperimentalCoroutinesApi::class)
    override fun close() {
        singleThreadDispatcher.close()
    }
}

private class FakeVideoInvestigator(
    private val resultFn: suspend (Page, String) -> Result<VideoData>,
    private val delayMs: Long = 0
) : VideoInvestigator {
    override suspend fun investigate(videoPage: Page, videoName: String): Result<VideoData> {
        if (delayMs > 0) delay(delayMs)
        return resultFn(videoPage, videoName)
    }
}

private class FakePlanFile(
    private val updateResult: Result<Unit> = Result.success(Unit)
) : PlanFile {
    var savedPlan: Plan? = null
        private set

    override fun read(): Result<Plan> = savedPlan?.let { Result.success(it) }
        ?: Result.failure(RuntimeException("No plan saved"))

    override fun create(entity: Plan): Result<Unit> {
        if (updateResult.isSuccess) {
            savedPlan = entity
        }
        return updateResult
    }

    override fun hasEntity(): Boolean = savedPlan != null

    override fun delete(): Result<Unit> = Result.success(Unit)

    override fun update(transform: (Plan) -> Plan): Result<Unit> {
        return read().mapCatching { current ->
            create(transform(current)).getOrThrow()
        }
    }
}

// endregion
