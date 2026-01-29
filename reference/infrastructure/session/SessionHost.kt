package com.github.jason_skd.infrastructure.session

import com.microsoft.playwright.Page

interface SessionHost : AutoCloseable {
    fun newPage(url: String): Page
    fun isAuthenticated(): Result<Unit>
    override fun close()
}