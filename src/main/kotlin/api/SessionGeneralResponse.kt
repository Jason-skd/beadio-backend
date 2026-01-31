package com.github.jasonskd.api

import kotlinx.serialization.Serializable
import service.session.SessionState

@Serializable
sealed class SessionGeneralResponse() : GeneralResponse<Unit> {
    override val data: Unit? = null

    @Serializable
    data class Ready(override val message: String) : SessionGeneralResponse() {
    }

    @Serializable
    data class Processing(override val message: String) : SessionGeneralResponse() {
    }

    @Serializable
    data class Failed(override val message: String) : SessionGeneralResponse() {
    }

    companion object {
        fun from(sessionState: SessionState): SessionGeneralResponse = when (sessionState) {
            is SessionState.Ready -> Ready(sessionState.displayName)
            is SessionState.Failed -> Failed(sessionState.displayName)
            else -> Processing(sessionState.displayName)
        }
    }
}