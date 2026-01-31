package di

import domain.SupportedSite
import infrastructure.persistent.JsonTokenRepository
import infrastructure.persistent.TokenRepository
import infrastructure.session.BrowserConfig
import org.koin.core.module.dsl.singleOf
import org.koin.core.parameter.parametersOf
import org.koin.dsl.bind
import org.koin.dsl.module
import service.session.SessionStateMachineFactory
import service.session.SessionStateMachineImpl
import service.session.SessionsManager
import service.session.SessionsManagerImpl

val sessionModule = module {
    single { BrowserConfig(headless = true, channel = "chrome") }

    factory<TokenRepository> { (site: SupportedSite) ->
        JsonTokenRepository(site.name)
    }

    single<SessionStateMachineFactory> {
        val browserConfig: BrowserConfig = get()

        SessionStateMachineFactory { site ->
            SessionStateMachineImpl(
                tokenRepository = get { parametersOf(site) },
                authenticator = site.authenticatorFactory(browserConfig.channel),
                sessionHostFactory = site.sessionHostFactory(browserConfig)
            )
        }
    }

    singleOf(::SessionsManagerImpl) bind SessionsManager::class
}