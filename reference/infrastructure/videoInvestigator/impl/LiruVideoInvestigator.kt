package com.github.jason_skd.infrastructure.videoInvestigator.impl

import com.github.jason_skd.infrastructure.videoInvestigator.VideoData
import com.github.jason_skd.infrastructure.videoInvestigator.VideoInvestigator
import com.github.jason_skd.service.setPlan.PlanException
import com.github.jason_skd.util.deformatDuration.deformatDuration
import com.microsoft.playwright.Page
import com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat

class LiruVideoInvestigator : VideoInvestigator {
    override suspend fun investigate(videoPage: Page): Result<VideoData> = runCatching {
        // 是否观看完成
        val completedLocator = videoPage.locator(".tips-completion")
        completedLocator.waitFor()
        val completedText = completedLocator.textContent()

        // 总时长
        val formattedDurationLocator = videoPage.locator(".vjs-duration-display")
        assertThat(formattedDurationLocator)
            .not()
            .hasText("00:00")

        val formattedDurationText = formattedDurationLocator.textContent()

        // 观看时长
        val watchedLocator = videoPage.locator(".num-gksc span")

        watchedLocator.waitFor()
        val watchedText = watchedLocator.textContent()

        // 统一转换数据
        VideoData(
            finished = completedText.contains("已完成"),
            duration = deformatDuration(formattedDurationText),
            watched = watchedText.toInt(),
        )
    }.recoverCatching {
        throw PlanException.PlaywrightException("Failed to investigate video", it)
    }
}