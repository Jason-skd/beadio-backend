package domain

import com.github.jasonskd.api.SessionRouteException
import infrastructure.session.Authenticator
import infrastructure.session.BrowserConfig
import infrastructure.session.SessionHost
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlin.test.*

class SupportedSiteTest {

    // region fromName - 名称解析

    @Test
    fun `fromName returns Liru for valid name`() {
        val result = SupportedSite.fromName("Liru")

        assertEquals(SupportedSite.Liru, result)
    }

    @Test
    fun `fromName is case insensitive - lowercase`() {
        val result = SupportedSite.fromName("liru")

        assertEquals(SupportedSite.Liru, result)
    }

    @Test
    fun `fromName is case insensitive - uppercase`() {
        val result = SupportedSite.fromName("LIRU")

        assertEquals(SupportedSite.Liru, result)
    }

    @Test
    fun `fromName returns null for unknown name`() {
        val result = SupportedSite.fromName("Unknown")

        assertNull(result)
    }

    @Test
    fun `fromName returns null for empty string`() {
        val result = SupportedSite.fromName("")

        assertNull(result)
    }

    // endregion

    // region entries

    @Test
    fun `entries returns all supported sites`() {
        val entries = SupportedSite.entries()

        assertTrue(entries.contains(SupportedSite.Liru))
        assertEquals(1, entries.size)
    }

    // endregion

    // region properties

    @Test
    fun `Liru name property returns Liru`() {
        assertEquals("Liru", SupportedSite.Liru.name)
    }

    @Test
    fun `Liru displayName returns chinese name`() {
        assertEquals("砺儒云课堂", SupportedSite.Liru.displayName)
    }

    // endregion

    // region factory methods - 类型契约验证

    @Test
    fun `sessionHostFactory returns a function that produces SessionHost`() {
        val browserConfig = BrowserConfig(headless = true, channel = "chrome")

        val factory: (String) -> SessionHost = SupportedSite.Liru.sessionHostFactory(browserConfig)

        assertNotNull(factory)
    }

    @Test
    fun `authenticatorFactory returns an Authenticator`() {
        val authenticator: Authenticator = SupportedSite.Liru.authenticatorFactory("chrome")

        assertNotNull(authenticator)
        authenticator.close()
    }

    // endregion

    // region serialization

    @Test
    fun `serialize Liru to string`() {
        val json = Json.encodeToString(SupportedSite.serializer(), SupportedSite.Liru)

        assertEquals("\"Liru\"", json)
    }

    @Test
    fun `deserialize string to Liru`() {
        val site = Json.decodeFromString(SupportedSite.serializer(), "\"Liru\"")

        assertEquals(SupportedSite.Liru, site)
    }

    @Test
    fun `deserialize is case sensitive - throws for lowercase`() {
        assertFailsWith<SerializationException> {
            Json.decodeFromString(SupportedSite.serializer(), "\"liru\"")
        }
    }

    @Test
    fun `deserialize unknown site throws SerializationException`() {
        assertFailsWith<SerializationException> {
            Json.decodeFromString(SupportedSite.serializer(), "\"Unknown\"")
        }
    }

    // endregion

    // region Map key serialization

    @Test
    fun `SupportedSite as Map key serializes to string key`() {
        val map: Map<SupportedSite, String> = mapOf(SupportedSite.Liru to "value")

        val json = Json.encodeToString(
            kotlinx.serialization.serializer<Map<SupportedSite, String>>(),
            map
        )

        assertEquals("""{"Liru":"value"}""", json)
    }

    @Test
    fun `deserialize Map with SupportedSite key`() {
        val json = """{"Liru":"value"}"""

        val map = Json.decodeFromString(
            kotlinx.serialization.serializer<Map<SupportedSite, String>>(),
            json
        )

        assertEquals("value", map[SupportedSite.Liru])
    }

    // endregion
}
