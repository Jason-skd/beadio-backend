package infrastructure.session

import infrastructure.session.SessionException.*
import kotlin.test.*

class AuthenticatorContractTest {

    // region authenticate success

    @Test
    fun `authenticate returns success with storage state json when login succeeds`() {
        val storageState = """{"cookies":[],"origins":[]}"""
        val authenticator = FakeAuthenticator(result = Result.success(storageState))

        val result = authenticator.authenticate("chrome")

        assertTrue(result.isSuccess)
        assertEquals(storageState, result.getOrNull())
    }

    // endregion

    // region authenticate failure

    @Test
    fun `authenticate returns failure with LoginTimeoutException when user does not login within timeout`() {
        val authenticator = FakeAuthenticator(
            result = Result.failure(LoginTimeoutException())
        )

        val result = authenticator.authenticate("chrome")

        assertTrue(result.isFailure)
        assertIs<LoginTimeoutException>(result.exceptionOrNull())
    }

    @Test
    fun `authenticate returns failure with LoginCanceledException when user closes browser`() {
        val authenticator = FakeAuthenticator(
            result = Result.failure(LoginCanceledException())
        )

        val result = authenticator.authenticate("chrome")

        assertTrue(result.isFailure)
        assertIs<LoginCanceledException>(result.exceptionOrNull())
    }

    @Test
    fun `authenticate returns failure with UnknownPlaywrightException on unexpected error`() {
        val cause = RuntimeException("browser crashed")
        val authenticator = FakeAuthenticator(
            result = Result.failure(UnknownPlaywrightException(cause = cause))
        )

        val result = authenticator.authenticate("chrome")

        assertTrue(result.isFailure)
        val exception = assertIs<UnknownPlaywrightException>(result.exceptionOrNull())
        assertSame(cause, exception.cause)
    }

    // endregion
}

private class FakeAuthenticator(
    private val result: Result<String>
) : Authenticator {
    override fun authenticate(channel: String): Result<String> = result
}