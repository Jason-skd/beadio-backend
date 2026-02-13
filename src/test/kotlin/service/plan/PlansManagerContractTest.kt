package service.plan

import domain.Course
import domain.Plan
import domain.SupportedSite
import domain.Video
import infrastructure.persistent.PlanFile
import kotlin.io.path.*
import kotlin.test.*

/**
 * PlansManager 契约测试
 * 基于 GWT 规格验证计划管理功能
 */
class PlansManagerContractTest {

    private lateinit var tempDir: java.nio.file.Path

    @BeforeTest
    fun setup() {
        tempDir = createTempDirectory("plans-test-")
    }

    @AfterTest
    fun cleanup() {
        tempDir.toFile().deleteRecursively()
    }

    // region 1. getAllPlanNames

    @Test
    fun `GWT 1-1 getAllPlanNames returns empty list when directory does not exist`() {
        val nonExistentDir = tempDir.resolve("nonexistent")
        val manager = PlansManagerImpl(
            planFileFactory = { FakePlanStorage() },
            plansDirectory = nonExistentDir
        )

        val result = manager.getAllPlanNames()

        assertEquals(emptyList(), result)
    }

    @Test
    fun `GWT 1-2 getAllPlanNames returns empty list when directory is empty`() {
        val manager = PlansManagerImpl(
            planFileFactory = { FakePlanStorage() },
            plansDirectory = tempDir
        )

        val result = manager.getAllPlanNames()

        assertEquals(emptyList(), result)
    }

    @Test
    fun `GWT 1-3 getAllPlanNames returns sorted plan names from json files`() {
        tempDir.resolve("bravo.json").writeText("{}")
        tempDir.resolve("alpha.json").writeText("{}")
        tempDir.resolve("charlie.json").writeText("{}")
        tempDir.resolve("not-a-plan.txt").writeText("ignore")

        val manager = PlansManagerImpl(
            planFileFactory = { FakePlanStorage() },
            plansDirectory = tempDir
        )

        val result = manager.getAllPlanNames()

        assertEquals(listOf("alpha", "bravo", "charlie"), result)
    }

    // endregion

    // region 2. getPlan

    @Test
    fun `GWT 2-1 getPlan returns plan when it exists`() {
        val plan = Plan(
            name = "test-plan",
            sites = mapOf(
                SupportedSite.Liru to mapOf(
                    "Math" to Course(
                        name = "Math",
                        url = "http://example.com/math",
                        videos = mapOf("Lesson1" to Video("Lesson1", "http://example.com/v1"))
                    )
                )
            )
        )
        val fakePlanStorage = FakePlanStorage(plan = plan)
        val manager = PlansManagerImpl(
            planFileFactory = { fakePlanStorage },
            plansDirectory = tempDir
        )

        val result = manager.getPlan("test-plan")

        assertTrue(result.isSuccess)
        assertEquals(plan, result.getOrThrow())
    }

    @Test
    fun `GWT 2-2 getPlan returns failure with PlanNotFoundException when plan does not exist`() {
        val manager = PlansManagerImpl(
            planFileFactory = { FakePlanStorage() },
            plansDirectory = tempDir
        )

        val result = manager.getPlan("nonexistent")

        assertTrue(result.isFailure)
        val exception = assertIs<PlanNotFoundException>(result.exceptionOrNull())
        assertEquals("nonexistent", exception.planName)
    }

    @Test
    fun `GWT 2-3 getPlan reuses cached PlanFile for same name`() {
        var factoryCallCount = 0
        val plan = Plan(name = "cached", sites = emptyMap())
        val manager = PlansManagerImpl(
            planFileFactory = {
                factoryCallCount++
                FakePlanStorage(plan = plan)
            },
            plansDirectory = tempDir
        )

        manager.getPlan("cached")
        manager.getPlan("cached")

        assertEquals(1, factoryCallCount)
    }

    // endregion

    // region 3. deletePlan

    @Test
    fun `GWT 3-1 deletePlan succeeds when plan exists`() {
        val plan = Plan(name = "to-delete", sites = emptyMap())
        val fakePlanStorage = FakePlanStorage(plan = plan)
        val manager = PlansManagerImpl(
            planFileFactory = { fakePlanStorage },
            plansDirectory = tempDir
        )

        val result = manager.deletePlan("to-delete")

        assertTrue(result.isSuccess)
        assertNull(fakePlanStorage.plan)
    }

    @Test
    fun `GWT 3-2 deletePlan returns failure with PlanNotFoundException when plan does not exist`() {
        val manager = PlansManagerImpl(
            planFileFactory = { FakePlanStorage() },
            plansDirectory = tempDir
        )

        val result = manager.deletePlan("nonexistent")

        assertTrue(result.isFailure)
        val exception = assertIs<PlanNotFoundException>(result.exceptionOrNull())
        assertEquals("nonexistent", exception.planName)
    }

    @Test
    fun `GWT 3-3 deletePlan removes cached PlanFile after successful deletion`() {
        var factoryCallCount = 0
        val plan = Plan(name = "delete-cache", sites = emptyMap())
        val manager = PlansManagerImpl(
            planFileFactory = {
                factoryCallCount++
                FakePlanStorage(plan = plan)
            },
            plansDirectory = tempDir
        )

        // First access caches the PlanFile
        manager.getPlan("delete-cache")
        assertEquals(1, factoryCallCount)

        // Delete removes the cache
        manager.deletePlan("delete-cache")

        // Next access creates a new PlanFile
        manager.getPlan("delete-cache")
        assertEquals(2, factoryCallCount)
    }

    // endregion

    // region 4. PlanNotFoundException

    @Test
    fun `GWT 4-1 PlanNotFoundException has correct displayName`() {
        val exception = PlanNotFoundException("MyPlan")

        assertTrue(exception.displayName.contains("MyPlan"))
        assertEquals("计划不存在: MyPlan", exception.displayName)
    }

    // endregion
}

// region Fake Implementations

private class FakePlanStorage(
    var plan: Plan? = null
) : PlanFile {
    override fun read(): Result<Plan> =
        plan?.let { Result.success(it) } ?: Result.failure(Exception("No plan"))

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
        return read().mapCatching { current ->
            create(transform(current)).getOrThrow()
        }
    }
}

// endregion
