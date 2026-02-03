package util.state

import domain.InvalidStateException
import mu.KLogger
import util.logger.CustomException
import util.logger.log

/**
 * 状态持有者接口
 * 实现此接口的类可以使用 requireState 扩展函数
 */
interface StateHolder<S : State> {
    val currentState: S
}

/**
 * 可转换状态持有者接口
 * 实现此接口的类可以使用 transitionToFailed, getOrTransitionFailed 和 runOrTransitionFailed 扩展函数
 *
 * @param S 状态类型
 * @param F 失败状态类型 (必须是 S 的子类型)
 */
interface TransitionableStateHolder<S : State, F : S> : StateHolder<S> {
    val logger: KLogger

    /**
     * 从异常创建失败状态
     */
    fun createFailedState(exception: Throwable): F

    /**
     * 执行状态转换
     * 实现类需要提供具体实现（通常是更新内部 MutableStateFlow）
     */
    fun transitionTo(newState: S)
}

/**
 * 验证当前状态是否为期望类型
 * @return 成功时返回转型后的状态，失败时返回 InvalidStateException
 *
 * 注：使用 StateHolder<*> 是因为 Kotlin 无法从 receiver 推断双泛型参数
 * 类型安全由 State 接口约束保证，错误使用会在运行时立即失败
 */
inline fun <reified T : State> StateHolder<*>.requireState(): Result<T> {
    val current = currentState
    return if (current is T) {
        Result.success(current)
    } else {
        Result.failure(
            InvalidStateException(
                expectedState = T::class.simpleName ?: "Unknown",
                actualState = current::class.simpleName ?: "Unknown"
            )
        )
    }
}

/**
 * 转换到失败状态并记录日志
 * 根据异常类型自动选择日志级别
 */
fun <S : State, F : S> TransitionableStateHolder<S, F>.transitionToFailed(exception: Throwable) {
    transitionTo(createFailedState(exception))
    if (exception is CustomException) {
        logger.log(exception)
    } else {
        logger.error { exception }
    }
}

/**
 * Result<T>.getOrElse + transitionToFailed + return 的模板代码简化
 * @return T? 成功时返回值，失败时 transition 并返回 null (配合 ?: return@launch 使用)
 */
inline fun <S : State, F : S, T> TransitionableStateHolder<S, F>.getOrTransitionFailed(
    result: Result<T>,
    transform: (Throwable) -> Throwable = { it }
): T? = result.fold(
    onSuccess = { it },
    onFailure = { error ->
        transitionToFailed(transform(error))
        null
    }
)

/**
 * runCatching + transitionToFailed + return 的模板代码简化
 */
inline fun <S : State, F : S, T> TransitionableStateHolder<S, F>.runOrTransitionFailed(
    transform: (Throwable) -> Throwable = { it },
    block: () -> T
): T? = getOrTransitionFailed(runCatching(block), transform)