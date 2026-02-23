package di

import infrastructure.browser.BrowserDetector
import infrastructure.browser.BrowserDetectorFactory
import infrastructure.persistent.ConfigFile
import infrastructure.persistent.JsonConfigFile
import org.koin.dsl.module
import service.config.ConfigService
import service.config.ConfigServiceImpl

val configModule = module {
    single<BrowserDetector> { BrowserDetectorFactory.create() }
    single<ConfigFile> { JsonConfigFile() }
    single<ConfigService> { ConfigServiceImpl(configFile = get(), browserDetector = get()) }
}
