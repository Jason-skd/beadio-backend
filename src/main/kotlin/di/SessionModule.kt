package di

import domain.SupportedSite
import infrastructure.persistent.JsonTokenFile
import infrastructure.persistent.TokenFile
import infrastructure.session.BrowserConfig
import org.koin.core.parameter.parametersOf
import org.koin.dsl.module
import service.config.ConfigService
import service.session.SessionStateMachine
import service.session.SessionStateMachineImpl
import service.session.SessionsManager
import service.session.SessionsManagerImpl

val sessionModule = module {
    factory<TokenFile> { (site: SupportedSite) ->
        JsonTokenFile(site.name)
    }

    factory<SessionStateMachine> { (site: SupportedSite) ->
        val config = get<ConfigService>().getConfig().getOrThrow()
        val browserConfig = BrowserConfig(headless = true, channel = config.browserChannel)
        SessionStateMachineImpl(
            tokenFile = get { parametersOf(site) },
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