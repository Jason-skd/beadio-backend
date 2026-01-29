package com.github.jason_skd.domain

import com.github.jason_skd.infrastructure.session.Authenticator
import com.github.jason_skd.infrastructure.session.SessionHost
import com.github.jason_skd.infrastructure.session.impl.LiruAuthenticator
import com.github.jason_skd.infrastructure.session.impl.LiruSessionHost

sealed class SupportedSite(val name: String) {
    abstract fun sessionHostFactory(dependencies: SiteDependencies): (String) -> SessionHost
    abstract fun authenticatorFactory(dependencies: SiteDependencies): () -> Authenticator

    data object Liru : SupportedSite("liru") {
        override fun sessionHostFactory(dependencies: SiteDependencies): (String) -> SessionHost = { token: String ->
            LiruSessionHost(
                dependencies.playwright,
                token,
                dependencies.browserConfig
            )
        }

        override fun authenticatorFactory(dependencies: SiteDependencies): () -> Authenticator = {
            LiruAuthenticator(
                dependencies.playwright,
                dependencies.browserConfig.channel
            )
        }
    }

    companion object {
        private val entriesList: List<SupportedSite> by lazy { listOf(Liru) }
        fun fromName(name: String): SupportedSite? =
            entriesList.find { it.name.equals(name, ignoreCase = true) }
    }
}