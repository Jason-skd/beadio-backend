package infrastructure.session

import infrastructure.session.SessionCreatingException.LoginCanceledException
import infrastructure.session.SessionCreatingException.LoginTimeoutException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class AuthenticatorContractTest {

    // region authenticate success

    @Test
    fun `authenticate returns success with storage state json when login succeeds`() {
        val storageState = """{"cookies":[],"origins":[]}"""
        val authenticator = FakeAuthenticator(result = Result.success(storageState))

        val result = authenticator.authenticate()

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

        val result = authenticator.authenticate()

        assertTrue(result.isFailure)
        assertIs<LoginTimeoutException>(result.exceptionOrNull())
    }

    @Test
    fun `authenticate returns failure with LoginCanceledException when user closes browser`() {
        val authenticator = FakeAuthenticator(
            result = Result.failure(LoginCanceledException())
        )

        val result = authenticator.authenticate()

        assertTrue(result.isFailure)
        assertIs<LoginCanceledException>(result.exceptionOrNull())
    }

    // endregion
}

private class FakeAuthenticator(
    private val result: Result<String>
) : Authenticator {
    override fun authenticate(): Result<String> = result

    override fun close() {}
}