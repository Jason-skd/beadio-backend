package service.session

import infrastructure.persistent.TokenFile
import infrastructure.session.Authenticator
import infrastructure.session.SessionCreatingException
import infrastructure.session.SessionHost
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import mu.KotlinLogging
import util.logger.CustomException
import util.logger.log
import kotlin.concurrent.thread

/**
 * SessionStateMachine 实现
 * 管理单个网站的 session 创建和认证流程
 *
 * start() 是 fire-and-forget：
 * - 内部状态校验，不符合返回 Result.failure
 * - 实际工作在后台协程中异步执行
 * - 结果通过 state 呈现
 */
class SessionStateMachineImpl(
    private val tokenFile: TokenFile,
    private val authenticator: Authenticator,
    private val sessionHostFactory: (token: String) -> SessionHost
) : SessionStateMachine {

    private val logger = KotlinLogging.logger {}
    private val scope = CoroutineScope(Dispatchers.Default)

    private val _state = MutableStateFlow<SessionState>(SessionState.Idle)
    override val state: StateFlow<SessionState> = _state.asStateFlow()

    override fun start(): Result<Unit> {
        if (_state.value !is SessionState.Idle) {
            return Result.failure(
                SessionCreatingException.InvalidStateException(
                    expectedState = "Idle",
                    actualState = _state.value::class.simpleName ?: "Unknown"
                )
            )
        }

        scope.launch {
            transitionTo(SessionState.CheckingToken)

            // 检查是否有已保存的 token (Result<String?> 内部可空，不能用简化函数)
            val savedToken = checkSavedToken().getOrElse { exception ->
                transitionTo(SessionState.Failed(SessionCreatingException.TokenReadException(cause = exception)))
                return@launch
            }

            if (savedToken != null) {
                // 有 token，验证有效性
                transitionTo(SessionState.ValidatingSession)
                val isValid = validateToken(savedToken).getOrTransitionFailed() ?: return@launch

                if (isValid) {
                    // token 有效，创建 SessionHost
                    val sessionHost = runOrTransitionFailed { sessionHostFactory(savedToken) } ?: return@launch
                    transitionTo(SessionState.Ready(sessionHost))
                    return@launch
                } else {
                    // token 无效，删除并继续认证流程
                    tokenFile.delete()
                }
            }

            // 无 token 或 token 无效，执行认证
            transitionTo(SessionState.Authenticating)
            val newToken = authenticator.authenticate().getOrTransitionFailed() ?: return@launch

            // 保存新 token
            tokenFile.update(newToken).getOrElse { error ->
                logger.warn { "Token save failed: $error" }
            }

            // 创建 SessionHost
            val sessionHost = runOrTransitionFailed { sessionHostFactory(newToken) } ?: return@launch
            transitionTo(SessionState.Ready(sessionHost))
        }

        return Result.success(Unit)
    }

    override fun close() {
        thread {
            runCatching {
                if (_state.value is SessionState.Ready) {
                    (_state.value as SessionState.Ready).sessionHost.close()
                }

                authenticator.close()
            }
        }
    }

    /**
     * 检查是否有已保存的 token
     * @return Result<String?> 成功时返回 token（null为无token），失败时返回错误
     */
    private fun checkSavedToken(): Result<String?> {
        return if (tokenFile.hasEntity()) {
            tokenFile.read()
        } else {
            Result.success(null)
        }
    }

    /**
     * 验证 token 是否有效
     * @return Result<Boolean> 成功时返回 true/false，失败时返回错误
     */
    private fun validateToken(token: String): Result<Boolean> = runCatching {
        val sessionHost = sessionHostFactory(token)
        sessionHost.isAuthenticated().fold(
            onSuccess = { true },
            onFailure = {
                runCatching { sessionHost.close() }
                false
            }
        )
    }

    /**
     * 进行状态转移
     * 根据目标状态自动记录日志, 如果是Failed会额外记录
     */
    private fun transitionTo(newState: SessionState) {
        val current = _state.value
        logger.debug { "State transition: $current -> $newState" }
        _state.value = newState
        if (newState is SessionState.Failed) {
            val error = newState.exception
            if (error is CustomException) {
                logger.log(error)
            } else {
                logger.error { error }
            }
        }
    }

    /**
     * Result<T>.getOrElse + transitionTo(Failed) + return 的模板代码简化
     * @return T? 成功时返回值，失败时 transition 并返回 null (配合 ?: return@launch 使用)
     */
    private inline fun <T> Result<T>.getOrTransitionFailed(
        transform: (Throwable) -> Throwable = { it }
    ): T? = fold(
        onSuccess = { it },
        onFailure = { error ->
            transitionTo(SessionState.Failed(transform(error)))
            null
        }
    )

    /**
     * runCatching + transitionTo(Failed) + return 的模板代码简化
     */
    private inline fun <T> runOrTransitionFailed(
        transform: (Throwable) -> Throwable = { it },
        block: () -> T
    ): T? = runCatching(block).getOrTransitionFailed(transform)
}
