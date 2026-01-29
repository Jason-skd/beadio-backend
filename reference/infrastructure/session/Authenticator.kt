package com.github.jason_skd.infrastructure.session

interface Authenticator : AutoCloseable {
    fun authenticate(): Result<String>
    override fun close()
}