package nl.okkies.gamekings

import java.net.URI

/**
 * Ads on the hidden article page ([ArtikelActivity]). The page is never in view, and Google does not allow ads on
 * pages nobody can see, so the app does not request them. The page itself and its statistics do load.
 * Pure Kotlin (no Android), so it runs in plain unit tests.
 */
object Reclame {
    private val HOSTS = listOf("doubleclick.net", "googlesyndication.com", "googletagservices.com",
        "googleadservices.com", "2mdn.net", "adtrafficquality.google",
        // The comment box brings its own ads (measured 25-12-2026): Disqus' ad frame, then Taboola and its partners.
        "tempest.services.disqus.com", "taboola.com", "criteo.com", "criteo.net", "adnxs.com", "ad-score.com")
    private const val INIT = "/js/google/dfp-init.js"

    /**
     * What gamekings.tv's own ad loader leaves behind, without the part that fetches Google's script. The page calls
     * `googletag.cmd.push(…)` in several places; with an empty queue those calls do nothing instead of failing.
     */
    const val LEGE_WACHTRIJ = "window.googletag=window.googletag||{};googletag.cmd=googletag.cmd||[];"

    /** The replacement body for an ad request, or null when the request may go out. */
    fun vervanging(url: String): String? {
        val u = runCatching { URI(url.substringBefore('?').substringBefore('#')) }.getOrNull() ?: return null
        val host = u.host?.lowercase() ?: return null
        val pad = u.path.orEmpty()
        if (Ontleden.isGamekingsUrl(url) && pad.endsWith(INIT)) return LEGE_WACHTRIJ
        val google = host.startsWith("www.google.") || host == "google.com"
        val advertentie = HOSTS.any { host == it || host.endsWith(".$it") } || host.startsWith("adservice.google.") ||
            google && (pad.startsWith("/ads/") || pad.startsWith("/pagead/"))
        return if (advertentie) "" else null
    }
}
