package infrastructure.persistent

import domain.Config
import kotlin.io.path.Path

class JsonConfigFile : ConfigFile, JsonPersistent<Config>(
    serializer = Config.serializer(),
    path = Path("data/config.json")
)
