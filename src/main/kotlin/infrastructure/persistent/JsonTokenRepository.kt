package infrastructure.persistent

import kotlinx.serialization.builtins.serializer
import kotlin.io.path.Path

class JsonTokenRepository(
    siteName: String
) : TokenRepository, JsonPersistent<String>(
    serializer = String.serializer(),
    path = Path("data/tokens/$siteName.json")
)