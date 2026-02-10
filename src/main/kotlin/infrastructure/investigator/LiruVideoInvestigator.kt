package infrastructure.investigator

import com.microsoft.playwright.Page
import util.deformatDuration.deformatDuration

class LiruVideoInvestigator : VideoInvestigator {
    override suspend fun investigate(videoPage: Page, videoName: String): Result<VideoData> = runCatching {
        // 是否观看完成
        val completedLocator = videoPage.locator(".tips-completion")
        completedLocator.waitFor()
        val completedText = completedLocator.textContent()

        // 总时长
        val formattedDurationLocator = videoPage.locator(".vjs-duration-display")
        // 等待视频播放器加载完成，duration 不再是初始值 "00:00"
        videoPage.waitForFunction("() => document.querySelector('.vjs-duration-display')?.textContent !== '0:00'")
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
        throw InvestigatorException.VideoInvestigationFailedException(videoName, it)
    }
}