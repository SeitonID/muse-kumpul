package id.seiton.musehub.engine

/**
 * Blocks third-party ad/analytics tracker pixels inside the embedded WebView.
 * Fixes the ERR_NAME_NOT_RESOLVED tracker spam observed in muse-desktop and speeds up page load.
 */
object TrackerBlocker {
    private val BLOCKED_HOST_SUFFIXES = listOf(
        "doubleclick.net",
        "fbthirdpartypixel.com",
        "pixel.tapad.com",
        "googletagmanager.com",
        "google-analytics.com",
        "googlesyndication.com",
        "googleadservices.com",
        "connect.facebook.net",
        "tr.snapchat.com",
        "sc-static.net",
        "ads-twitter.com",
        "analytics.tiktok.com",
        "bat.bing.com",
        "hotjar.com",
    )

    fun shouldBlockUrl(url: String?): Boolean {
        if (url.isNullOrBlank()) return false
        val low = url.lowercase()
        val hostStart = low.indexOf("://").let { if (it >= 0) it + 3 else 0 }
        val hostEnd = low.indexOfAny(charArrayOf('/', '?', '#'), hostStart).let { if (it < 0) low.length else it }
        val host = low.substring(hostStart, hostEnd).substringBefore(':')
        if (host.isEmpty()) return false
        return BLOCKED_HOST_SUFFIXES.any { suffix ->
            host == suffix || host.endsWith(".$suffix")
        }
    }
}
