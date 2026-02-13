package util.state

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import mu.KLogger
import util.logger.CustomException
import util.logger.log

abstract class LoggingStateMachine<S : State>(
    initialState: S,
    dispatcher: CoroutineDispatcher = Dispatchers.Default
) : AbstractStateMachine<S>(initialState, dispatcher) {

    protected abstract val logger: KLogger

    override fun transitionTo(newState: S) {
        val oldState = state.value
        super.transitionTo(newState)
        logger.debug { "State: ${oldState::class.simpleName} -> ${newState::class.simpleName}" }
        if (newState is FailedState) {
            val exception = newState.exception
            if (exception is CustomException) {
                logger.log(exception)
            } else {
                logger.error { exception.message }
            }
        }
    }

    override fun onCleanupError(e: Exception) {
        logger.error(e) { "Cleanup failed" }
    }
}
