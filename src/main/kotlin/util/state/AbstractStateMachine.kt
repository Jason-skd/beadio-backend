package util.state

import domain.InvalidStateException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import mu.KLogger
import util.logger.CustomException
import util.logger.log

/**
 * 抽象状态机基类
 * 提供状态转换基础设施，transitionTo 为 protected，外部无法操作状态
 *
 * @param S 状态类型
 * @param initialState 初始状态
 */
abstract class AbstractStateMachine<S : State>(
    initialState: S
) : AutoCloseable {

    protected abstract val logger: KLogger

    private val _state = MutableStateFlow(initialState)
    val state: StateFlow<S> = _state.asStateFlow()

    /**
     * 创建状态不匹配异常
     * 子类可以覆盖此方法以返回模块特定的异常类型
     */
    protected fun createInvalidStateException(expectedState: String, actualState: String): Throwable {
        return InvalidStateException(expectedState, actualState)
    }

    /**
     * 清理资源
     * 子类必须清理自己的资源
     */
    protected abstract suspend fun cleanup()

    /**
     * 验证当前状态是否为期望类型
     * @return 成功时返回转型后的状态，失败时返回 InvalidStateException
     */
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

    /**
     * 执行状态转换并记录日志
     * protected - 只有子类可以调用
     */
    protected fun transitionTo(newState: S) {
        val oldState = _state.value
        _state.value = newState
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

    /**
     * Result<T>.getOrElse + transitionTo(Failed) + return 的模板代码简化
     * @return T? 成功时返回值，失败时 transition 并返回 null (配合 ?: return@launch 使用)
     */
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

    /**
     * runCatching + transitionTo(Failed) + return 的模板代码简化
     */
    protected inline fun <T> runOrTransitionFailed(
        crossinline failedStateFactory: (Throwable) -> S,
        block: () -> T
    ): T? {
        return getOrTransitionFailed(runCatching(block), failedStateFactory)
    }

    override fun close() {
        CoroutineScope(Dispatchers.Default).launch {
            try {
                cleanup()
            }
            catch (e: Exception) {
                logger.error(e) { "Error during cleanup" }
            }
        }
    }
}