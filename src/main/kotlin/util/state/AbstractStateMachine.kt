package util.state

import domain.InvalidStateException
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

abstract class AbstractStateMachine<S : State>(
    initialState: S,
    dispatcher: CoroutineDispatcher = Dispatchers.Default
) : AutoCloseable {

    private val _state = MutableStateFlow(initialState)
    val state: StateFlow<S> = _state.asStateFlow()

    protected val scope = CoroutineScope(dispatcher + SupervisorJob())

    protected open fun transitionTo(newState: S) {
        _state.value = newState
    }

    protected fun createInvalidStateException(expectedState: String, actualState: String): Throwable {
        return InvalidStateException(expectedState, actualState)
    }

    protected inline fun <reified T : S> requireState(): Result<T> {
        val current = state.value
        return if (current is T) {
            Result.success(current)
        } else {
            Result.failure(
                createInvalidStateException(
                    expectedState = T::class.simpleName ?: "Unknown",
                    actualState = current::class.simpleName ?: "Unknown"
                )
            )
        }
    }

    protected inline fun <T> getOrTransitionFailed(
        result: Result<T>,
        crossinline failedStateFactory: (Throwable) -> S,
    ): T? {
        return result.fold(
            onSuccess = { it },
            onFailure = { error ->
                transitionTo(failedStateFactory(error))
                null
            }
        )
    }

    protected inline fun <T> runOrTransitionFailed(
        crossinline failedStateFactory: (Throwable) -> S,
        block: () -> T
    ): T? {
        return getOrTransitionFailed(runCatching(block), failedStateFactory)
    }

    protected open suspend fun onCleanup() {}

    protected open fun onCleanupError(e: Exception) {}

    override fun close() {
        CoroutineScope(Dispatchers.Default).launch {
            try {
                scope.cancel()
                scope.coroutineContext[Job]!!.join()
                onCleanup()
            } catch (e: Exception) {
                onCleanupError(e)
            }
        }
    }
}
