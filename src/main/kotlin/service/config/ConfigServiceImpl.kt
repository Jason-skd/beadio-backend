package service.config

import domain.Config
import infrastructure.browser.BrowserDetector
import infrastructure.persistent.ConfigFile

class ConfigServiceImpl(
    private val configFile: ConfigFile,
    private val browserDetector: BrowserDetector
) : ConfigService {
    override fun getAvailableBrowserChannels() = browserDetector.detectAvailableChannels()

    override fun getConfig(): Result<Config> {
        if (!configFile.hasEntity()) return Result.failure(ConfigException.ConfigNotFoundException())
        return configFile.read()
    }

    override fun updateConfig(config: Config): Result<Unit> {
        val available = getAvailableBrowserChannels()
        if (config.browserChannel !in available) {
            return Result.failure(ConfigException.InvalidBrowserChannelException(config.browserChannel))
        }
        return configFile.create(config)
            .recoverCatching { throw ConfigException.ConfigSaveFailedException(it) }
    }

    override fun configExists(): Boolean = configFile.hasEntity()
}
