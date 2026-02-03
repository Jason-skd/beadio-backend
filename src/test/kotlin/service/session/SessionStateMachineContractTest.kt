package service.session

import infrastructure.session.SessionCreatingException
import infrastructure.session.SessionHost
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlin.test.*

/**
 * SessionStateMachine 契约测试
 * 验证 fire-and-forget + 内部状态校验 + Result 返回值
 */
class SessionStateMachineContractTest {

    private lateinit var stateMachine: FakeSessionStateMachine

    @BeforeTest
    fun setUp() {
        stateMachine = FakeSessionStateMachine()
    }

    @AfterTest
    fun tearDown() {
        stateMachine.close()
    }

    // region initial state

    @Test
    fun `initial state is Idle`() {
        assertEquals(SessionState.Idle, stateMachine.state.value)
    }

    // endregion

    // region start state validation

    @Test
    fun `start returns success when in Idle state`() {
        val result = stateMachine.start()

        assertTrue(result.isSuccess)
    }

    @Test
    fun `start returns failure with InvalidStateException when not in Idle state`() {
        runBlocking {
            stateMachine.targetState = SessionState.Ready(FakeSessionHost())
            stateMachine.start()
            waitForTerminalState(stateMachine)

            val result = stateMachine.start()

            assertTrue(result.isFailure)
            assertIs<SessionCreatingException.InvalidStateException>(result.exceptionOrNull())
        }
    }

    @Test
    fun `start does not change state when validation fails`() {
        runBlocking {
            stateMachine.targetState = SessionState.Ready(FakeSessionHost())
            stateMachine.start()
            waitForTerminalState(stateMachine)
            val stateBefore = stateMachine.state.value

            stateMachine.start()

            assertEquals(stateBefore, stateMachine.state.value)
        }
    }

    // endregion

    // region start success

    @Test
    fun `start transitions to Ready when authentication succeeds`() {
        runBlocking {
            stateMachine.targetState = SessionState.Ready(FakeSessionHost())

            stateMachine.start()
            waitForTerminalState(stateMachine)

            assertIs<SessionState.Ready>(stateMachine.state.value)
        }
    }

    // endregion

    // region start failure

    @Test
    fun `start transitions to Failed when authentication fails`() {
        runBlocking {
            val error = RuntimeException("auth failed")
            stateMachine.targetState = SessionState.Failed(error)

            stateMachine.start()
            waitForTerminalState(stateMachine)

            val state = assertIs<SessionState.Failed>(stateMachine.state.value)
            assertSame(error, state.exception)
        }
    }

    // endregion

    // region close

    @Test
    fun `close releases resources`() {
        stateMachine.close()

        assertTrue(stateMachine.closed)
    }

    // endregion

    // region exception displayName

    @Test
    fun `InvalidStateException has correct displayName`() {
        val exception = SessionCreatingException.InvalidStateException(
            expectedState = "Idle",
            actualState = "Ready"
        )

        assertTrue(exception.displayName.contains("Idle"))
        assertTrue(exception.displayName.contains("Ready"))
    }

    // endregion

    private suspend fun waitForTerminalState(
        machine: SessionStateMachine,
        timeoutMs: Long = 1000
    ) {
        withTimeout(timeoutMs) {
            machine.state.first { state ->
                state is SessionState.Ready || state is SessionState.Failed
            }
        }
    }
}

/**
 * Fake SessionStateMachine 实现，展示契约：
 * - fire-and-forget：start() 立即返回，协程异步执行
 * - 内部状态校验：返回 Result.failure 而非抛异常
 * - 结果通过 StateFlow 呈现
 */
private class FakeSessionStateMachine(
    var targetState: SessionState = SessionState.Ready(FakeSessionHost())
) : SessionStateMachine {

    private val _state = MutableStateFlow<SessionState>(SessionState.Idle)
    override val state: StateFlow<SessionState> = _state.asStateFlow()

    var closed = false
        private set

    override fun start(): Result<Unit> {
        if (_state.value !is SessionState.Idle) {
            return Result.failure(
                SessionCreatingException.InvalidStateException(
                    expectedState = "Idle",
                    actualState = _state.value::class.simpleName ?: "Unknown"
                )
            )
        }

        // 模拟异步状态转移
        _state.value = targetState
        return Result.success(Unit)
    }

    override fun close() {
        closed = true
    }
}

private class FakeSessionHost : SessionHost {
    override val dispatcher: CoroutineDispatcher = Dispatchers.IO.limitedParallelism(1)
    override fun newPage(url: String?) = Result.success(stubPage())
    override fun isAuthenticated() = Result.success(Unit)
    override fun close() {}

    private fun stubPage(): com.microsoft.playwright.Page = java.lang.reflect.Proxy.newProxyInstance(
        com.microsoft.playwright.Page::class.java.classLoader,
        arrayOf(com.microsoft.playwright.Page::class.java)
    ) { _, _, _ -> null } as com.microsoft.playwright.Page
}
