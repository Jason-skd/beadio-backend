package infrastructure.browser

fun interface BrowserDetector {
    fun detectAvailableChannels(): List<String>
}
