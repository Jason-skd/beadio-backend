package service.session

import domain.SupportedSite

fun interface SessionStateMachineFactory {
    fun create(site: SupportedSite): SessionStateMachine
}