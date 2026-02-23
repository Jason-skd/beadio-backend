package infrastructure.browser

import java.io.File

class MacBrowserDetector : BrowserDetector {
    override fun detectAvailableChannels(): List<String> {
        val channels = mutableListOf<String>()
        if (File("/Applications/Google Chrome.app").exists()) channels.add("chrome")
        if (File("/Applications/Microsoft Edge.app").exists()) channels.add("msedge")
        return channels
    }
}
