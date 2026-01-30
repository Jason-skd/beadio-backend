package service.session

import domain.SupportedSite
import infrastructure.session.SessionHost
import mu.KotlinLogging
import java.util.concurrent.ConcurrentHashMap

class SessionsManagerImpl(
    private val factory: SessionStateMachineFactory
) : SessionsManager {

    private val logger = KotlinLogging.logger {}
    private val machines = ConcurrentHashMap<SupportedSite, SessionStateMachine>()

    override fun create(site: SupportedSite): Result<Unit> {
        val newMachine = factory.create(site)
        val existing = machines.putIfAbsent(site, newMachine)

        return if (existing != null) {
            newMachine.close()
            logger.debug { "Session already exists for site: ${site.name}" }
            Result.failure(SessionManagerException.SessionAlreadyExistsException(site))
        } else {
            newMachine.start()
            logger.info { "Session created for site: ${site.name}" }
            Result.success(Unit)
        }
    }

    override fun getState(site: SupportedSite): Result<SessionState> {
        val machine = machines[site]
            ?: return Result.failure(SessionManagerException.SessionNotFoundException(site))
        return Result.success(machine.state.value)
    }

    override fun retry(site: SupportedSite): Result<Unit> {
        val oldMachine = machines.remove(site)
            ?: return Result.failure(SessionManagerException.SessionNotFoundException(site))

        oldMachine.close()
        logger.info { "Retrying session for site: ${site.name}" }

        val newMachine = factory.create(site)
        machines[site] = newMachine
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

    override fun close() {
        logger.info { "Closing all sessions (${machines.size} total)" }
        machines.values.forEach { it.close() }
        machines.clear()
    }
}