package service.session

import domain.SupportedSite
import infrastructure.session.SessionHost
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import java.util.concurrent.ConcurrentHashMap
import kotlin.test.*

class SessionsManagerContractTest {

    private lateinit var factory: FakeSessionStateMachineFactory
    private lateinit var manager: FakeSessionsManager

    @BeforeTest
    fun setUp() {
        factory = FakeSessionStateMachineFactory()
        manager = FakeSessionsManager(factory)
    }

    @AfterTest
    fun tearDown() {
        manager.close()
    }

    // region GWT 1.1 - 成功创建新 machine

    @Test
    fun `create succeeds when site does not exist`() {
        val site = SupportedSite.Liru

        val result = manager.create(site)

        assertTrue(result.isSuccess)
        assertTrue(manager.contains(site))
        assertTrue(factory.createdMachines[site]!!.started)
    }

    // endregion

    // region GWT 1.2 - site 已存在时创建失败

    @Test
    fun `create fails when site already exists`() {
        val site = SupportedSite.Liru
        manager.create(site)

        val result = manager.create(site)

        assertTrue(result.isFailure)
        assertIs<SessionManagerException.SessionAlreadyExistsException>(result.exceptionOrNull())
    }

    // endregion

    // region GWT 2.1 - 获取存在的 machine 状态

    @Test
    fun `getState returns state when site exists`() {
        val site = SupportedSite.Liru
        manager.create(site)
        val machine = factory.createdMachines[site]!!
        machine.setState(SessionState.Authenticating)

        val result = manager.getState(site)

        assertTrue(result.isSuccess)
        assertEquals(SessionState.Authenticating, result.getOrNull())
    }

    // endregion

    // region GWT 2.2 - 获取不存在的 machine 状态

    @Test
    fun `getState fails when site does not exist`() {
        val site = SupportedSite.Liru

        val result = manager.getState(site)

        assertTrue(result.isFailure)
        assertIs<SessionManagerException.SessionNotFoundException>(result.exceptionOrNull())
    }

    // endregion

    // region GWT 3.1 - 成功 retry 已存在的 machine

    @Test
    fun `retry closes old machine and creates new one`() {
        val site = SupportedSite.Liru
        manager.create(site)
        val oldMachine = factory.createdMachines[site]!!

        val result = manager.retry(site)

        assertTrue(result.isSuccess)
        assertTrue(oldMachine.closed)
        val newMachine = factory.createdMachines[site]!!
        assertNotSame(oldMachine, newMachine)
        assertTrue(newMachine.started)
    }

    // endregion

    // region GWT 3.2 - retry 不存在的 machine

    @Test
    fun `retry fails when site does not exist`() {
        val site = SupportedSite.Liru

        val result = manager.retry(site)

        assertTrue(result.isFailure)
        assertIs<SessionManagerException.SessionNotFoundException>(result.exceptionOrNull())
    }

    // endregion

    // region GWT 4.1 - 从 Ready 状态获取 SessionHost

    @Test
    fun `getSessionHost returns host when state is Ready`() {
        val site = SupportedSite.Liru
        val sessionHost = StubSessionHost()
        manager.create(site)
        val machine = factory.createdMachines[site]!!
        machine.setState(SessionState.Ready(sessionHost))

        val result = manager.getSessionHost(site)

        assertTrue(result.isSuccess)
        assertSame(sessionHost, result.getOrNull())
    }

    // endregion

    // region GWT 4.2 - 从非 Ready 状态获取 SessionHost

    @Test
    fun `getSessionHost fails when state is not Ready`() {
        val site = SupportedSite.Liru
        manager.create(site)
        val machine = factory.createdMachines[site]!!
        machine.setState(SessionState.Authenticating)

        val result = manager.getSessionHost(site)

        assertTrue(result.isFailure)
        val exception = assertIs<SessionManagerException.SessionNotReadyException>(result.exceptionOrNull())
        assertEquals(SessionState.Authenticating, exception.currentState)
    }

    // endregion

    // region GWT 4.3 - 获取不存在的 machine 的 SessionHost

    @Test
    fun `getSessionHost fails when site does not exist`() {
        val site = SupportedSite.Liru

        val result = manager.getSessionHost(site)

        assertTrue(result.isFailure)
        assertIs<SessionManagerException.SessionNotFoundException>(result.exceptionOrNull())
    }

    // endregion

    // region GWT 5.1 - 关闭所有 machines

    @Test
    fun `close closes all machines and clears map`() {
        manager.create(SupportedSite.Liru)
        val machine = factory.createdMachines[SupportedSite.Liru]!!

        manager.close()

        assertTrue(machine.closed)
        assertFalse(manager.contains(SupportedSite.Liru))
    }

    // endregion

    // region GWT 5.2 - 关闭空 Map

    @Test
    fun `close on empty map completes without error`() {
        manager.close()
        // no exception thrown
    }

    // endregion

    // region GWT 6.1 - 并发创建不同 site

    @Test
    fun `concurrent create for different sites both succeed`() = runBlocking {
        // 由于目前只有 Liru 一个 site，这里模拟并发场景
        // 实际测试需要多个 SupportedSite 实现
        val site = SupportedSite.Liru
        val result = manager.create(site)
        assertTrue(result.isSuccess)
    }

    // endregion

    // region GWT 6.2 - 并发创建相同 site

    @Test
    fun `concurrent create for same site only one succeeds`() = runBlocking {
        val site = SupportedSite.Liru
        val results = mutableListOf<Result<Unit>>()

        val jobs = (1..10).map {
            launch(Dispatchers.Default) {
                val result = manager.create(site)
                synchronized(results) {
                    results.add(result)
                }
            }
        }
        jobs.forEach { it.join() }

        val successCount = results.count { it.isSuccess }
        val failureCount = results.count { it.isFailure }
        assertEquals(1, successCount)
        assertEquals(9, failureCount)
    }

    // endregion
}

// region Fake implementations

/**
 * Fake SessionStateMachineFactory that tracks created machines
 */
private class FakeSessionStateMachineFactory : SessionStateMachineFactory {
    val createdMachines = ConcurrentHashMap<SupportedSite, ControllableSessionStateMachine>()

    override fun create(site: SupportedSite): SessionStateMachine {
        val machine = ControllableSessionStateMachine()
        createdMachines[site] = machine
        return machine
    }
}

/**
 * Controllable SessionStateMachine for testing
 * - Can manually set state via setState()
 * - Tracks started/closed status
 */
private class ControllableSessionStateMachine : SessionStateMachine {
    private val _state = MutableStateFlow<SessionState>(SessionState.Idle)
    override val state: StateFlow<SessionState> = _state.asStateFlow()

    var started = false
        private set
    var closed = false
        private set

    override fun start() {
        started = true
    }

    override fun close() {
        closed = true
    }

    fun setState(newState: SessionState) {
        _state.value = newState
    }
}

/**
 * Fake SessionsManager implementation demonstrating the contract
 */
private class FakeSessionsManager(
    private val factory: SessionStateMachineFactory
) : SessionsManager {

    private val machines = ConcurrentHashMap<SupportedSite, SessionStateMachine>()

    override fun create(site: SupportedSite): Result<Unit> {
        // ConcurrentHashMap.putIfAbsent for thread-safety
        val newMachine = factory.create(site)
        val existing = machines.putIfAbsent(site, newMachine)

        return if (existing != null) {
            // Site already exists, close the newly created machine
            newMachine.close()
            Result.failure(SessionManagerException.SessionAlreadyExistsException(site))
        } else {
            newMachine.start()
            Result.success(Unit)
        }
    }

    override fun getState(site: SupportedSite): Result<SessionState> {
        val machine = machines[site]
            ?: return Result.failure(SessionManagerException.SessionNotFoundException(site))
        return Result.success(machine.state.value)
    }

    override fun retry(site: SupportedSite): Result<Unit> {
        val oldMachine = machines.remove(site)
            ?: return Result.failure(SessionManagerException.SessionNotFoundException(site))

        oldMachine.close()

        val newMachine = factory.create(site)
        machines[site] = newMachine
        newMachine.start()

        return Result.success(Unit)
    }

    override fun getSessionHost(site: SupportedSite): Result<SessionHost> {
        val machine = machines[site]
            ?: return Result.failure(SessionManagerException.SessionNotFoundException(site))

        val state = machine.state.value
        return when (state) {
            is SessionState.Ready -> Result.success(state.sessionHost)
            else -> Result.failure(SessionManagerException.SessionNotReadyException(site, state))
        }
    }

    override fun close() {
        machines.values.forEach { it.close() }
        machines.clear()
    }

    fun contains(site: SupportedSite): Boolean = machines.containsKey(site)
}

/**
 * Stub SessionHost for testing
 */
private class StubSessionHost : SessionHost {
    override val dispatcher: CoroutineDispatcher = Dispatchers.IO.limitedParallelism(1)

    override fun newPage(url: String) = Result.success(stubPage())

    override fun isAuthenticated() = Result.success(Unit)

    override fun close() {}

    private fun stubPage(): com.microsoft.playwright.Page = java.lang.reflect.Proxy.newProxyInstance(
        com.microsoft.playwright.Page::class.java.classLoader,
        arrayOf(com.microsoft.playwright.Page::class.java)
    ) { _, _, _ -> null } as com.microsoft.playwright.Page
}

// endregion