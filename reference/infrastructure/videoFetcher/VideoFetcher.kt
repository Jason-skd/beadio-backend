package com.github.jason_skd.infrastructure.videoFetcher

import com.github.jason_skd.domain.Video
import com.microsoft.playwright.Page

fun interface VideoFetcher {
    fun fetch(coursePage: Page): Result<List<Video>>
}