package service.session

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

private class FakeSessionStateMachine(
    var targetState: SessionState = SessionState.Ready(FakeSessionHost())
) : SessionStateMachine {

    private val _state = MutableStateFlow<SessionState>(SessionState.Idle)
    override val state: StateFlow<SessionState> = _state.asStateFlow()

    var closed = false
        private set

    override fun start() {
        _state.value = targetState
    }

    override fun close() {
        closed = true
    }
}

private class FakeSessionHost : SessionHost {
    override val dispatcher: CoroutineDispatcher = Dispatchers.IO.limitedParallelism(1)
    override fun newPage(url: String) = Result.success(stubPage())
    override fun isAuthenticated() = Result.success(Unit)
    override fun close() {}

    private fun stubPage(): com.microsoft.playwright.Page = java.lang.reflect.Proxy.newProxyInstance(
        com.microsoft.playwright.Page::class.java.classLoader,
        arrayOf(com.microsoft.playwright.Page::class.java)
    ) { _, _, _ -> null } as com.microsoft.playwright.Page
}