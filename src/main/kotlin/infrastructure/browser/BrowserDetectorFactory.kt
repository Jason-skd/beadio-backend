package infrastructure.browser

object BrowserDetectorFactory {
    fun create(): BrowserDetector {
        val os = System.getProperty("os.name").lowercase()
        return when {
            os.contains("mac") || os.contains("darwin") -> MacBrowserDetector()
            os.contains("windows") -> WindowsBrowserDetector()
            else -> MacBrowserDetector()
        }
    }
}
