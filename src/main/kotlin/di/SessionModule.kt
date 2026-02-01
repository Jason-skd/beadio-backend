package di

import domain.SupportedSite
import infrastructure.persistent.JsonTokenRepository
import infrastructure.persistent.TokenRepository
import infrastructure.session.BrowserConfig
import org.koin.core.parameter.parametersOf
import org.koin.dsl.module
import service.session.SessionStateMachine
import service.session.SessionStateMachineImpl
import service.session.SessionsManager
import service.session.SessionsManagerImpl

val sessionModule = module {
    single { BrowserConfig(headless = true, channel = "chrome") }

    factory<TokenRepository> { (site: SupportedSite) ->
        JsonTokenRepository(site.name)
    }

    factory<SessionStateMachine> { (site: SupportedSite) ->
        val browserConfig: BrowserConfig = get()

        SessionStateMachineImpl(
            tokenRepository = get { parametersOf(site) },
            authenticator = site.authenticatorFactory(browserConfig.channel),
            sessionHostFactory = site.sessionHostFactory(browserConfig)
        )
    }

    single<SessionsManager> {
        SessionsManagerImpl(
            sessionStateMachineFactory = { site: SupportedSite ->
                get<SessionStateMachine> { parametersOf(site) }
            }
        )
    }
}