package service.config

import domain.Config

interface ConfigService {
    fun getConfig(): Result<Config>
    fun updateConfig(config: Config): Result<Unit>
    fun getAvailableBrowserChannels(): List<String>
    fun configExists(): Boolean
}
