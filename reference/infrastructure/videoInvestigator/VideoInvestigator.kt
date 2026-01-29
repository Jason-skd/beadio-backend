package com.github.jason_skd.infrastructure.videoInvestigator

import com.microsoft.playwright.Page

fun interface VideoInvestigator {
    suspend fun investigate(videoPage: Page): Result<VideoData>
}