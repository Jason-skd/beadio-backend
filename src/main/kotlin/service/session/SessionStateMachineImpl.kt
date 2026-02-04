package service.session

import infrastructure.persistent.TokenFile
import infrastructure.session.Authenticator
import infrastructure.session.SessionCreatingException
import infrastructure.session.SessionHost
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import mu.KLogger
import mu.KotlinLogging
import util.state.AbstractStateMachine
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
) : SessionStateMachine, AbstractStateMachine<SessionState>(SessionState.Idle) {

    override val logger: KLogger = KotlinLogging.logger {}
    private val scope = CoroutineScope(Dispatchers.Default)

    override fun start(): Result<Unit> {
        requireState<SessionState.Idle>().getOrElse { return Result.failure(it) }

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
                val isValid = getOrTransitionFailed(validateToken(savedToken), failedStateFactory = { exc -> SessionState.Failed(exc) }) ?: return@launch

                if (isValid) {
                    // token 有效，创建 SessionHost
                    val sessionHost = runOrTransitionFailed(
                        failedStateFactory = { exc -> SessionState.Failed(exc) },
                        block = { sessionHostFactory(savedToken) }
                    ) ?: return@launch
                    transitionTo(SessionState.Ready(sessionHost))
                    return@launch
                } else {
                    // token 无效，删除并继续认证流程
                    tokenFile.delete()
                }
            }

            // 无 token 或 token 无效，执行认证
            transitionTo(SessionState.Authenticating)
            val newToken = getOrTransitionFailed(result = authenticator.authenticate(),
                failedStateFactory = {exc -> SessionState.Failed(exc)} ) ?: return@launch

            // 保存新 token
            tokenFile.update(newToken).getOrElse { error ->
                logger.warn { "Token save failed: $error" }
            }

            // 创建 SessionHost
            val sessionHost = runOrTransitionFailed(
                failedStateFactory = { exc -> SessionState.Failed(exc) },
                block = { sessionHostFactory(newToken) }
            ) ?: return@launch
            transitionTo(SessionState.Ready(sessionHost))
        }

        return Result.success(Unit)
    }

    override suspend fun cleanup() {
        scope.cancel()

        scope.coroutineContext[Job]?.join()

        // 3. 清理资源（这会在所有协程取消后执行）
        val currentState = state.value
        if (currentState is SessionState.Ready) {
            currentState.sessionHost.close()
        }
        authenticator.close()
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
}
