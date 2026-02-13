package service.session

import infrastructure.persistent.TokenFile
import infrastructure.session.Authenticator
import infrastructure.session.SessionCreatingException
import infrastructure.session.SessionHost
import kotlinx.coroutines.launch
import mu.KLogger
import mu.KotlinLogging
import util.state.LoggingStateMachine

class SessionStateMachineImpl(
    private val tokenFile: TokenFile,
    private val authenticator: Authenticator,
    private val sessionHostFactory: (token: String) -> SessionHost
) : SessionStateMachine, LoggingStateMachine<SessionState>(SessionState.Idle) {

    override val logger: KLogger = KotlinLogging.logger {}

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
                val isValid = getOrTransitionFailed(
                    validateToken(savedToken),
                    failedStateFactory = { exc -> SessionState.Failed(exc) }) ?: return@launch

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
            val newToken = getOrTransitionFailed(
                result = authenticator.authenticate(),
                failedStateFactory = { exc -> SessionState.Failed(exc) }) ?: return@launch

            // 保存新 token
            tokenFile.create(newToken).getOrElse { error ->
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

    override suspend fun onCleanup() {
        val currentState = state.value
        if (currentState is SessionState.Ready) {
            currentState.sessionHost.close()
        }
        authenticator.close()
    }

    private fun checkSavedToken(): Result<String?> {
        return if (tokenFile.hasEntity()) {
            tokenFile.read()
        } else {
            Result.success(null)
        }
    }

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
