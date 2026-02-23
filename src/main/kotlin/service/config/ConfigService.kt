package service.config

import domain.Config

interface ConfigService {
    fun getConfig(): Config
    fun updateConfig(config: Config): Result<Unit>
    fun getAvailableBrowserChannels(): List<String>
}
