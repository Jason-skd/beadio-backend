package domain

import infrastructure.fetcher.CourseFetcher
import infrastructure.fetcher.LiruCourseFetcher
import infrastructure.fetcher.LiruVideoFetcher
import infrastructure.fetcher.VideoFetcher
import infrastructure.investigator.LiruVideoInvestigator
import infrastructure.investigator.VideoInvestigator
import infrastructure.player.LiruVideoPlayer
import infrastructure.player.VideoPlayer
import infrastructure.session.*
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder

@Serializable(with = SupportedSiteSerializer::class)
sealed class SupportedSite {
    abstract val name: String
    abstract val displayName: String

    abstract fun sessionHostFactory(browserConfig: BrowserConfig): (String) -> SessionHost
    abstract fun authenticatorFactory(channel: String): Authenticator
    abstract fun courseFetcherFactory(): CourseFetcher
    abstract fun videoFetcherFactory(): VideoFetcher
    abstract fun investigatorFactory(): VideoInvestigator
    abstract fun videoPlayerFactory(): VideoPlayer

    data object Liru : SupportedSite() {
        override val name: String = "Liru"
        override val displayName: String = "砺儒云课堂"

        override fun sessionHostFactory(browserConfig: BrowserConfig): (String) -> SessionHost =
            { token -> LiruSessionHost(token, browserConfig) }

        override fun authenticatorFactory(channel: String): Authenticator =
            LiruAuthenticator(channel)

        override fun courseFetcherFactory(): CourseFetcher = LiruCourseFetcher()

        override fun videoFetcherFactory(): VideoFetcher = LiruVideoFetcher()

        override fun investigatorFactory(): VideoInvestigator = LiruVideoInvestigator()

        override fun videoPlayerFactory(): VideoPlayer = LiruVideoPlayer()
    }

    companion object {
        private val all: List<SupportedSite> by lazy { listOf(Liru) }
        private val nameMap: Map<String, SupportedSite> by lazy {
            all.associateBy { it.name.lowercase() }
        }

        fun fromName(name: String): SupportedSite? = nameMap[name.lowercase()]
        fun entries(): List<SupportedSite> = all
    }
}

internal object SupportedSiteSerializer : KSerializer<SupportedSite> {
    override val descriptor: SerialDescriptor =
        PrimitiveSerialDescriptor("SupportedSite", PrimitiveKind.STRING)

    override fun serialize(encoder: Encoder, value: SupportedSite) {
        encoder.encodeString(value.name)
    }

    override fun deserialize(decoder: Decoder): SupportedSite {
        val name = decoder.decodeString()
        return SupportedSite.entries().find { it.name == name }
            ?: throw SerializationException("Unknown SupportedSite: $name")
    }
}