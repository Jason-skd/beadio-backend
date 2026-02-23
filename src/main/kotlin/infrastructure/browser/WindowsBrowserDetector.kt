package infrastructure.browser

import java.io.File

class WindowsBrowserDetector : BrowserDetector {
    override fun detectAvailableChannels(): List<String> {
        val channels = mutableListOf<String>()

        val chromePaths = listOf(
            "C:\\Program Files\\Google\\Chrome\\Application\\chrome.exe",
            System.getenv("LOCALAPPDATA")?.let { "$it\\Google\\Chrome\\Application\\chrome.exe" }
        )
        if (chromePaths.any { it != null && File(it).exists() }) channels.add("chrome")

        val edgePaths = listOf(
            "C:\\Program Files (x86)\\Microsoft\\Edge\\Application\\msedge.exe",
            "C:\\Program Files\\Microsoft\\Edge\\Application\\msedge.exe"
        )
        if (edgePaths.any { File(it).exists() }) channels.add("msedge")

        return channels
    }
}
