package service.plan

import com.microsoft.playwright.Page
import domain.InvalidStateException
import domain.Plan
import domain.SupportedSite
import domain.Video
import infrastructure.fetcher.CourseFetcher
import infrastructure.fetcher.FetchedCourse
import infrastructure.fetcher.FetcherException
import infrastructure.fetcher.VideoFetcher
import infrastructure.persistent.PlanFile
import infrastructure.session.SessionHost
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import service.session.SessionState
import service.session.SessionsManager
import java.lang.reflect.Proxy
import kotlin.test.*

/**
 * PlanCreationManager 契约测试
 * 基于 GWT 规格验证多网站计划创建流程
 */
class PlanCreationManagerContractTest {

    private val createdManagers = mutableListOf<PlanCreationManager>()

    @AfterTest
    fun cleanup() {
        createdManagers.forEach { it.close() }
        createdManagers.clear()
    }

    // region 1. Factory.create

    @Test
    fun `GWT 1-1 factory create returns success when all sessions are ready`() {
        val factory = createFactory(readySites = setOf(SupportedSite.Liru))

        val result = factory.create(listOf(SupportedSite.Liru))

        assertTrue(result.isSuccess)
        val manager = result.getOrThrow()
        createdManagers.add(manager)
        assertIs<PlanCreationState.Idle>(manager.state.value)
    }

    @Test
    fun `GWT 1-2 factory create returns failure when some sessions are not ready`() {
        val factory = createFactory(
            readySites = emptySet(),
            authenticatingSites = setOf(SupportedSite.Liru)
        )

        val result = factory.create(listOf(SupportedSite.Liru))

        assertTrue(result.isFailure)
        val exception = assertIs<PlanCreationException.SessionsNotReadyException>(result.exceptionOrNull())
        assertEquals(listOf(SupportedSite.Liru), exception.notReadySites)
    }

    @Test
    fun `GWT 1-3 factory create returns failure when session does not exist`() {
        val factory = createFactory(readySites = emptySet())

        val result = factory.create(listOf(SupportedSite.Liru))

        assertTrue(result.isFailure)
        val exception = assertIs<PlanCreationException.SessionsNotReadyException>(result.exceptionOrNull())
        assertEquals(listOf(SupportedSite.Liru), exception.notReadySites)
    }

    // endregion

    // region 2. fetchAllCourses

    @Test
    fun `GWT 2-1 fetchAllCourses succeeds and transitions to AwaitingCourseSelection`() {
        runBlocking {
            val courses = listOf(FetchedCourse("Math", "url1"))
            val manager = createManagerFromFactory(
                readySites = setOf(SupportedSite.Liru),
                coursesMap = mapOf("Liru" to Result.success(courses))
            )

            val result = manager.fetchAllCourses()

            assertTrue(result.isSuccess)

            waitForState<PlanCreationState.AwaitingCourseSelection>(manager)
            val finalState = manager.state.value
            assertIs<PlanCreationState.AwaitingCourseSelection>(finalState)
            assertEquals(courses, finalState.courses["Liru"])
        }
    }

    @Test
    fun `GWT 2-2 fetchAllCourses transitions to Failed when fetcher fails`() {
        runBlocking {
            val manager = createManagerFromFactory(
                readySites = setOf(SupportedSite.Liru),
                coursesMap = mapOf(
                    "Liru" to Result.failure(
                        FetcherException.CourseFetchFailedException("Liru", RuntimeException("network error"))
                    )
                )
            )

            manager.fetchAllCourses()

            waitForState<PlanCreationState.Failed>(manager)
            assertIs<PlanCreationState.Failed>(manager.state.value)
        }
    }

    @Test
    fun `GWT 2-3 fetchAllCourses returns failure when not in Initialized state`() {
        runBlocking {
            val manager = createManagerFromFactory(readySites = setOf(SupportedSite.Liru))

            // Transition to a different state first
            manager.fetchAllCourses()
            waitForState<PlanCreationState.AwaitingCourseSelection>(manager)

            // Now try to call fetchAllCourses again
            val result = manager.fetchAllCourses()

            assertTrue(result.isFailure)
            assertIs<InvalidStateException>(result.exceptionOrNull())
        }
    }

    // endregion

    // region 3. fetchVideos

    @Test
    fun `GWT 3-1 fetchVideos succeeds and transitions to AwaitingPlanSave`() {
        runBlocking {
            val courses = listOf(FetchedCourse("Math", "url1"))
            val videos = listOf(Video("Lesson1", "v1"))
            val manager = createManagerFromFactory(
                readySites = setOf(SupportedSite.Liru),
                coursesMap = mapOf("Liru" to Result.success(courses)),
                videosMap = mapOf("Liru" to mapOf("Math" to Result.success(videos)))
            )

            manager.fetchAllCourses()
            waitForState<PlanCreationState.AwaitingCourseSelection>(manager)

            val result = manager.fetchVideos(mapOf("Liru" to listOf(0)))

            assertTrue(result.isSuccess)

            waitForState<PlanCreationState.AwaitingPlanSave>(manager)
            assertIs<PlanCreationState.AwaitingPlanSave>(manager.state.value)
        }
    }

    @Test
    fun `GWT 3-2 fetchVideos transitions to Failed when video fetcher fails`() {
        runBlocking {
            val courses = listOf(FetchedCourse("Math", "url1"))
            val manager = createManagerFromFactory(
                readySites = setOf(SupportedSite.Liru),
                coursesMap = mapOf("Liru" to Result.success(courses)),
                videosMap = mapOf(
                    "Liru" to mapOf(
                        "Math" to Result.failure<List<Video>>(
                            FetcherException.VideoFetchFailedException("Math", RuntimeException("error"))
                        )
                    )
                )
            )

            manager.fetchAllCourses()
            waitForState<PlanCreationState.AwaitingCourseSelection>(manager)

            manager.fetchVideos(mapOf("Liru" to listOf(0)))
            waitForTerminalState(manager)

            assertIs<PlanCreationState.Failed>(manager.state.value)
        }
    }

    @Test
    fun `GWT 3-3 fetchVideos returns failure when not in AwaitingCourseSelection state`() {
        val manager = createManagerFromFactory(readySites = setOf(SupportedSite.Liru))

        val result = manager.fetchVideos(mapOf("Liru" to listOf(0)))

        assertTrue(result.isFailure)
        assertIs<InvalidStateException>(result.exceptionOrNull())
    }

    @Test
    fun `GWT 3-4 fetchVideos returns failure with IndexOutOfBoundsException when index out of bounds`() {
        runBlocking {
            val courses = listOf(FetchedCourse("Math", "url1"))
            val manager = createManagerFromFactory(
                readySites = setOf(SupportedSite.Liru),
                coursesMap = mapOf("Liru" to Result.success(courses))
            )

            manager.fetchAllCourses()
            waitForState<PlanCreationState.AwaitingCourseSelection>(manager)

            val result = manager.fetchVideos(mapOf("Liru" to listOf(5)))

            assertTrue(result.isFailure)
            assertIs<PlanCreationException.IndexOutOfBoundsException>(result.exceptionOrNull())
        }
    }

    // endregion

    // region 4. savePlan

    @Test
    fun `GWT 4-1 savePlan succeeds and transitions to Completed`() {
        runBlocking {
            val courses = listOf(FetchedCourse("Math", "url1"))
            val videos = listOf(Video("Lesson1", "v1"))
            val planFile = FakePlanFile()
            val manager = createManagerFromFactory(
                readySites = setOf(SupportedSite.Liru),
                coursesMap = mapOf("Liru" to Result.success(courses)),
                videosMap = mapOf("Liru" to mapOf("Math" to Result.success(videos))),
                planFileFactory = { planFile }
            )

            manager.fetchAllCourses()
            waitForState<PlanCreationState.AwaitingCourseSelection>(manager)
            manager.fetchVideos(mapOf("Liru" to listOf(0)))
            waitForState<PlanCreationState.AwaitingPlanSave>(manager)

            val result = manager.savePlan("MyPlan")

            assertTrue(result.isSuccess)
            assertIs<PlanCreationState.Completed>(manager.state.value)
            assertEquals("MyPlan", (manager.state.value as PlanCreationState.Completed).planName)
            assertNotNull(planFile.savedPlan)
            assertEquals("MyPlan", planFile.savedPlan?.name)
        }
    }

    @Test
    fun `GWT 4-2 savePlan returns failure when plan file update fails`() {
        runBlocking {
            val courses = listOf(FetchedCourse("Math", "url1"))
            val videos = listOf(Video("Lesson1", "v1"))
            val planFile = FakePlanFile(updateResult = Result.failure(RuntimeException("disk full")))
            val manager = createManagerFromFactory(
                readySites = setOf(SupportedSite.Liru),
                coursesMap = mapOf("Liru" to Result.success(courses)),
                videosMap = mapOf("Liru" to mapOf("Math" to Result.success(videos))),
                planFileFactory = { planFile }
            )

            manager.fetchAllCourses()
            waitForState<PlanCreationState.AwaitingCourseSelection>(manager)
            manager.fetchVideos(mapOf("Liru" to listOf(0)))
            waitForState<PlanCreationState.AwaitingPlanSave>(manager)

            val result = manager.savePlan("MyPlan")

            assertTrue(result.isFailure)
            assertIs<PlanCreationException.PlanSaveFailedException>(result.exceptionOrNull())
            assertIs<PlanCreationState.Failed>(manager.state.value)
        }
    }

    @Test
    fun `GWT 4-3 savePlan returns failure when not in AwaitingPlanSave state`() {
        val manager = createManagerFromFactory(readySites = setOf(SupportedSite.Liru))

        val result = manager.savePlan("MyPlan")

        assertTrue(result.isFailure)
        assertIs<InvalidStateException>(result.exceptionOrNull())
    }

    // endregion

    // region 5. close

    @Test
    fun `GWT 5-1 close does not throw with initialized creators`() {
        val manager = createManagerFromFactory(readySites = setOf(SupportedSite.Liru))

        manager.close()
        createdManagers.remove(manager)
    }

    // endregion

    // region 6. 完整流程

    @Test
    fun `GWT 6-1 complete flow from fetchCourses to savePlan`() {
        runBlocking {
            val courses = listOf(FetchedCourse("Math", "url1"))
            val videos = listOf(Video("Lesson1", "v1"))
            val planFile = FakePlanFile()
            val manager = createManagerFromFactory(
                readySites = setOf(SupportedSite.Liru),
                coursesMap = mapOf("Liru" to Result.success(courses)),
                videosMap = mapOf("Liru" to mapOf("Math" to Result.success(videos))),
                planFileFactory = { planFile }
            )

            // Step 1: fetchAllCourses
            manager.fetchAllCourses()
            waitForState<PlanCreationState.AwaitingCourseSelection>(manager)

            // Step 2: fetchVideos
            manager.fetchVideos(mapOf("Liru" to listOf(0)))
            waitForState<PlanCreationState.AwaitingPlanSave>(manager)

            // Step 3: savePlan
            val result = manager.savePlan("MyPlan")

            assertTrue(result.isSuccess)
            assertIs<PlanCreationState.Completed>(manager.state.value)
            assertNotNull(planFile.savedPlan)
        }
    }

    // endregion

    // region 7. 异常 displayName

    @Test
    fun `GWT 7-1 InvalidStateException has correct displayName`() {
        val exception = InvalidStateException(
            expectedState = "Idle",
            actualState = "FetchingCourses"
        )

        assertTrue(exception.displayName.contains("Idle"))
        assertTrue(exception.displayName.contains("FetchingCourses"))
    }

    @Test
    fun `GWT 7-2 IndexOutOfBoundsException has correct displayName`() {
        val exception = PlanCreationException.IndexOutOfBoundsException(
            siteName = "Liru",
            index = 5,
            size = 2
        )

        assertTrue(exception.displayName.contains("Liru"))
        assertTrue(exception.displayName.contains("5"))
        assertTrue(exception.displayName.contains("2"))
    }

    @Test
    fun `GWT 7-3 PlanSaveFailedException has correct displayName`() {
        val exception = PlanCreationException.PlanSaveFailedException(
            planName = "MyPlan",
            cause = RuntimeException("error")
        )

        assertTrue(exception.displayName.contains("MyPlan"))
    }

    @Test
    fun `GWT 7-4 SiteFetchFailedException has correct displayName`() {
        val exception = PlanCreationException.SiteFetchFailedException(
            siteName = "Liru",
            cause = RuntimeException("error")
        )

        assertTrue(exception.displayName.contains("Liru"))
    }

    @Test
    fun `GWT 7-5 SessionsNotReadyException has correct displayName`() {
        val exception = PlanCreationException.SessionsNotReadyException(
            notReadySites = listOf(SupportedSite.Liru)
        )

        assertTrue(exception.displayName.contains("Liru"))
    }

    // endregion

    // region helper methods

    private fun createFactory(
        readySites: Set<SupportedSite> = emptySet(),
        authenticatingSites: Set<SupportedSite> = emptySet(),
        coursesMap: Map<String, Result<List<FetchedCourse>>> = emptyMap(),
        videosMap: Map<String, Map<String, Result<List<Video>>>> = emptyMap(),
        planFileFactory: (String) -> PlanFile = { FakePlanFile() }
    ): PlanCreationManagerFactory {
        val sessionsManager = FakeSessionsManager(readySites, authenticatingSites)

        val allSites = readySites + authenticatingSites
        val fakeCoursePageUrls = allSites.associate { site ->
            site.name to "https://example.com/${site.name}/courses"
        }

        val sitePlanCreatorFactory: (String, String, SessionHost) -> SitePlanCreator = { siteName, coursePageUrl, sessionHost ->
            SitePlanCreatorImpl(
                siteName = siteName,
                coursePageUrl = fakeCoursePageUrls[siteName] ?: coursePageUrl,
                sessionHost = sessionHost,
                courseFetcher = FakeCourseFetcher(coursesMap[siteName] ?: Result.success(emptyList())),
                videoFetcher = FakeVideoFetcher(videosMap[siteName] ?: emptyMap())
            )
        }

        return PlanCreationManagerFactoryImpl(
            sessionsManager = sessionsManager,
            sitePlanCreatorFactory = sitePlanCreatorFactory,
            planFileFactory = planFileFactory
        )
    }

    private fun createManagerFromFactory(
        readySites: Set<SupportedSite> = emptySet(),
        coursesMap: Map<String, Result<List<FetchedCourse>>> = emptyMap(),
        videosMap: Map<String, Map<String, Result<List<Video>>>> = emptyMap(),
        planFileFactory: (String) -> PlanFile = { FakePlanFile() }
    ): PlanCreationManager {
        val factory = createFactory(readySites, emptySet(), coursesMap, videosMap, planFileFactory)
        val result = factory.create(readySites.toList())
        assertTrue(result.isSuccess, "Failed to create manager: ${result.exceptionOrNull()}")
        val manager = result.getOrThrow()
        createdManagers.add(manager)
        return manager
    }

    private suspend inline fun <reified T : PlanCreationState> waitForState(
        manager: PlanCreationManager,
        timeoutMs: Long = 2000
    ) {
        withTimeout(timeoutMs) {
            manager.state.first { it is T }
        }
    }

    private suspend fun waitForTerminalState(
        manager: PlanCreationManager,
        timeoutMs: Long = 2000
    ) {
        withTimeout(timeoutMs) {
            manager.state.first { state ->
                state is PlanCreationState.AwaitingPlanSave ||
                    state is PlanCreationState.Completed ||
                    state is PlanCreationState.Failed
            }
        }
    }

    // endregion
}

// region Fake Implementations

private class FakeSessionsManager(
    private val readySites: Set<SupportedSite>,
    private val authenticatingSites: Set<SupportedSite> = emptySet()
) : SessionsManager {
    private val sessionHosts = mutableMapOf<SupportedSite, FakeSessionHost>()

    override fun create(site: SupportedSite): Result<Unit> = Result.success(Unit)

    override fun getState(site: SupportedSite): Result<SessionState> {
        return when (site) {
            in readySites -> {
                val host = sessionHosts.getOrPut(site) { FakeSessionHost() }
                Result.success(SessionState.Ready(host))
            }
            in authenticatingSites -> Result.success(SessionState.Authenticating)
            else -> Result.failure(RuntimeException("Session not found"))
        }
    }

    override fun retry(site: SupportedSite): Result<Unit> = Result.success(Unit)

    override fun getSessionHost(site: SupportedSite): Result<SessionHost> {
        return if (site in readySites) {
            val host = sessionHosts.getOrPut(site) { FakeSessionHost() }
            Result.success(host)
        } else {
            Result.failure(RuntimeException("Session not ready"))
        }
    }

    override fun close() {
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
            if (method.name == "navigate") null else null
        } as Page
        return Result.success(stubPage)
    }

    override fun isAuthenticated(): Result<Unit> = Result.success(Unit)

    @OptIn(ExperimentalCoroutinesApi::class)
    override fun close() {
        singleThreadDispatcher.close()
    }
}

private class FakeCourseFetcher(
    private val result: Result<List<FetchedCourse>>
) : CourseFetcher {
    override suspend fun fetch(page: Page, siteName: String): Result<List<FetchedCourse>> = result
}

private class FakeVideoFetcher(
    private val resultsMap: Map<String, Result<List<Video>>>
) : VideoFetcher {
    override suspend fun fetch(coursePage: Page, courseName: String): Result<List<Video>> {
        return resultsMap[courseName] ?: Result.success(emptyList())
    }
}

private class FakePlanFile(
    private val updateResult: Result<Unit> = Result.success(Unit)
) : PlanFile {
    var savedPlan: Plan? = null
        private set

    override fun read(): Result<Plan> = Result.failure(RuntimeException("Not implemented"))

    override fun update(entity: Plan): Result<Unit> {
        if (updateResult.isSuccess) {
            savedPlan = entity
        }
        return updateResult
    }

    override fun hasEntity(): Boolean = savedPlan != null

    override fun delete(): Result<Unit> = Result.success(Unit)
}

// endregion
