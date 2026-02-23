package service.config

import domain.Config
import infrastructure.browser.BrowserDetector
import infrastructure.persistent.ConfigFile

class ConfigServiceImpl(
    private val configFile: ConfigFile,
    private val browserDetector: BrowserDetector
) : ConfigService {
    override fun getAvailableBrowserChannels() = browserDetector.detectAvailableChannels()

    override fun getConfig(): Config {
        if (!configFile.hasEntity()) return buildDefault()
        return configFile.read().getOrElse { buildDefault() }
    }

    override fun updateConfig(config: Config): Result<Unit> {
        val available = getAvailableBrowserChannels()
        if (config.browserChannel !in available) {
            return Result.failure(ConfigException.InvalidBrowserChannelException(config.browserChannel))
        }
        return configFile.create(config)
            .recoverCatching { throw ConfigException.ConfigSaveFailedException(it) }
    }

    private fun buildDefault() = Config(browserChannel = getAvailableBrowserChannels().firstOrNull() ?: "chrome")
}
