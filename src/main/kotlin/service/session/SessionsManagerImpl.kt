package service.session

import domain.SupportedSite
import infrastructure.session.BrowserConfig
import infrastructure.session.SessionHost
import mu.KotlinLogging
import service.config.ConfigService
import java.util.concurrent.ConcurrentHashMap

class SessionsManagerImpl(
    private val configService: ConfigService,
    private val sessionStateMachineFactory: (SupportedSite, BrowserConfig) -> SessionStateMachine
) : SessionsManager {

    private val logger = KotlinLogging.logger {}
    private val machines = ConcurrentHashMap<SupportedSite, SessionStateMachine>()

    override suspend fun create(site: SupportedSite): Result<Unit> {
        val config = configService.getConfig()
            .getOrElse { return Result.failure(it) }
        val browserConfig = BrowserConfig(headless = true, channel = config.browserChannel)
        val newMachine = runCatching { sessionStateMachineFactory(site, browserConfig) }
            .getOrElse { return Result.failure(it) }
        val existing = machines.putIfAbsent(site, newMachine)

        return if (existing != null) {
            newMachine.close()
            Result.failure(SessionManagerException.SessionAlreadyExistsException(site))
        } else {
            // start() 返回值忽略：此时 machine 已加入 map，
            // start 失败会通过 state 呈现为 Failed，由 getState() 查询
            newMachine.start()
            Result.success(Unit)
        }
    }

    override fun getState(site: SupportedSite): Result<SessionState> {
        val machine = machines[site]
            ?: return Result.failure(SessionManagerException.SessionNotFoundException(site))
        return Result.success(machine.state.value)
    }

    override suspend fun retry(site: SupportedSite): Result<Unit> {
        val oldMachine = machines.remove(site)
            ?: return Result.failure(SessionManagerException.SessionNotFoundException(site))

        oldMachine.close()
        logger.info { "Retrying session for site: ${site.name}" }

        val config = configService.getConfig()
            .getOrElse { return Result.failure(it) }
        val browserConfig = BrowserConfig(headless = true, channel = config.browserChannel)
        val newMachine = runCatching { sessionStateMachineFactory(site, browserConfig) }
            .getOrElse { return Result.failure(it) }
        machines[site] = newMachine
        // start() 返回值忽略：retry 创建的是新 machine（Idle 状态），必定成功
        newMachine.start()

        return Result.success(Unit)
    }

    override fun getSessionHost(site: SupportedSite): Result<SessionHost> {
        val machine = machines[site]
            ?: return Result.failure(SessionManagerException.SessionNotFoundException(site))

        return when (val state = machine.state.value) {
            is SessionState.Ready -> Result.success(state.sessionHost)
            else -> Result.failure(SessionManagerException.SessionNotReadyException(site, state))
        }
    }

    override suspend fun close() {
        logger.info { "Closing all sessions (${machines.size} total)" }
        machines.values.forEach { it.close() }
        machines.clear()
    }
}