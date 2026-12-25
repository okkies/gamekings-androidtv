package nl.okkies.gamekings

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Typeface
import android.os.Bundle
import android.os.SystemClock
import android.text.Html
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/**
 * A news article in two layers:
 * - in front, the app's own reading view: title, date, header picture, the body as text with headings and
 *   pictures (from the REST API), a button for the video (our own player) and the phone QR;
 * - behind it, fully covered, the real gamekings.tv page in a WebView: logged in with the app's session, a normal
 *   browser user agent and cookies, so their statistics see exactly one visit per real opening. Ads are not requested
 *   ([Reclame]), because nobody would see them. The page is never in view, never focusable, never preloaded, does not play media (needs a user gesture) and does not follow
 *   navigations the page makes by itself. It is destroyed when the article closes.
 * Remote: up/down scroll, FF/REW a page, P+/P− text size, left/right between the buttons, OK, back closes.
 */
class ArtikelActivity : Activity() {
    private lateinit var web: WebView
    private lateinit var rol: ScrollView
    private lateinit var kolom: LinearLayout
    private lateinit var knoppen: LinearLayout
    private lateinit var qrKnop: TextView
    private val plaatjes = Plaatjes()
    private val teksten = mutableListOf<Pair<TextView, Float>>()   // text view + base size, for P+/P−
    private var url = ""
    private var titel = ""
    private var aflevering: Aflevering? = null
    private var geladenNa = -1L
    private var startMs = 0L
    private lateinit var sessie: Site
    private val links = linkedMapOf<String,String>()
    fun sluitOudeSessie(nieuw: Site) {
        if (::sessie.isInitialized && sessie !== nieuw) { web.stopLoading(); finish() }
    }

    private fun geldig() = !isFinishing && !isDestroyed && (application as GamekingsApp).site === sessie

    fun toonLinks() {
        if (links.isEmpty()) throw ActieFout("Geen koppelingen in dit artikel.")
        val doelen = links.keys.toList()
        android.app.AlertDialog.Builder(this).setTitle("Koppelingen")
            .setAdapter(dialoogKeuzes(links.values.toList())) { _, i ->
                val doel = doelen[i]
                if (Ontleden.isGamekingsUrl(doel)) startActivity(intent(this,doel,links.getValue(doel)))
                else startActivity(Paneel.intent(this,links.getValue(doel),listOf("Open op je telefoon", java.net.URI(doel).host),doel))
            }.create().toonInStijl()
    }

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        url = intent.getStringExtra("url").orEmpty()
        titel = intent.getStringExtra("titel").orEmpty()
        if (!Ontleden.isGamekingsUrl(url)) { logW("artikel: geen gamekings-url, niet geopend: $url"); finish(); return }

        // Behind: the real page, full screen size (so it renders as a normal visit), covered by the reading view.
        web = WebView(this).apply {
            isFocusable = false; isFocusableInTouchMode = false
            descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.cacheMode = WebSettings.LOAD_DEFAULT
            settings.mediaPlaybackRequiresUserGesture = true
            settings.userAgentString = browserAgent(settings.userAgentString)
            webViewClient = Klant()
        }
        CookieManager.getInstance().apply { setAcceptCookie(true); setAcceptThirdPartyCookies(web, true) }

        // In front: the reading view.
        kolom = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(150), dp(40), dp(150), dp(60)) }
        rol = ScrollView(this).apply { isFocusable = false; isVerticalScrollBarEnabled = true; addView(kolom) }
        qrKnop = actieKnop("Lees op je telefoon", "artikel_qr")
        knoppen = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        knoppen.addView(qrKnop)
        val onder = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(Kleur.TEGEL); setPadding(dp(48), dp(10), dp(48), dp(10))
        }
        onder.addView(tekst("▲▼ lezen  ·  P+/P− tekstgrootte  ·  terug", 12f),
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        onder.addView(knoppen)
        val voor = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(Kleur.ACHTERGROND); isClickable = true }
        voor.addView(rol, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        voor.addView(onder)

        val wortel = FrameLayout(this)
        wortel.addView(web, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        wortel.addView(voor, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        setContentView(wortel)
        Uitvoer.artikel = this

        kolom.addView(kop(titel.ifEmpty { "Artikel" }).accentStreep(Accent.NIEUWS))
        val laden = tekst("Laden…", 16f)
        kolom.addView(laden)
        qrKnop.requestFocus()

        val app = application as GamekingsApp
        sessie = app.site
        // The text: REST API (not a page view).
        app.achtergrond.execute {
            val r = runCatching { sessie.artikel(url) }
            runOnUiThread {
                if (!geldig()) return@runOnUiThread
                kolom.removeView(laden)
                r.onSuccess { (a, html) -> toon(a, html) }
                    .onFailure { kolom.addView(tekst("Dit artikel laat zich niet laden: ${it.message}. De QR hieronder opent het op je telefoon.", 18f)) }
            }
        }
        // The one visit: only here, only once per opening (not again on resume or after a config change).
        if (savedInstanceState == null) app.achtergrond.execute {
            val lijst = runCatching { sessie.webKoekjes() }.getOrDefault(emptyList())
            runOnUiThread {
                if (!geldig()) return@runOnUiThread
                val cm = CookieManager.getInstance()
                // Start with a clean app WebView jar, including after process death or an offline logout.
                WebStorage.getInstance().deleteAllData()
                cm.removeAllCookies {
                    fun plaats(n: Int) {
                        if (!geldig()) return
                        if (n < lijst.size) {
                            cm.setCookie(Site.BASIS,lijst[n]) { plaats(n+1) }
                            return
                        }
                        app.achtergrond.execute { cm.flush() }
                        startMs = SystemClock.elapsedRealtime()
                        web.loadUrl(url)
                    }
                    plaats(0)
                }
            }
        }
    }

    private fun zoom() = Voorkeuren(this).artikelZoom / 100f

    private fun schaal(t: TextView, basis: Float): TextView { t.textSize = basis * zoom(); teksten += t to basis; return t }

    private fun kop(t: CharSequence) = schaal(TextView(this).apply {
        text = t; setTextColor(Kleur.TEKST); typeface = Typeface.create(resources.getFont(R.font.archivonarrow), Typeface.BOLD); setLineSpacing(0f, 1.1f)
    }, 26f)

    private fun toon(a: Aflevering, html: String) {
        aflevering = a
        (kolom.getChildAt(0) as? TextView)?.inhoud()?.text = a.titel.ifEmpty { titel }
        val accent = when { a.premium -> Accent.PREMIUM; Site.CAT_VIDEOS in a.categorieen -> Accent.VIDEO; else -> Accent.NIEUWS }
        (kolom.getChildAt(0) as? TextView)?.accentStreep(accent)
        val wanneer = if (a.gepubliceerdMs > 0) Ontleden.wanneer(a.gepubliceerdMs, System.currentTimeMillis(), java.time.ZoneId.systemDefault()) else ""
        kolom.addView(schaal(tekst(listOf(wanneer, if (a.premium) "PREMIUM" else "").filter { it.isNotEmpty() }.joinToString("  ·  "), 13f, if (accent == Accent.NIEUWS) Kleur.GOUD else Kleur.GRIJS), 13f),
            marge(top = 8, onder = 20))
        (a.beeldGroot ?: a.beeld)?.let { kolom.addView(plaatje(it), marge(onder = 24)) }
        val tekstMetLinks = Html.fromHtml(html, Html.FROM_HTML_MODE_COMPACT)
        for (span in tekstMetLinks.getSpans(0,tekstMetLinks.length,android.text.style.URLSpan::class.java)) {
            val doel = runCatching { java.net.URI(url).resolve(span.url) }.getOrNull() ?: continue
            if (!Ontleden.geldigeLink(doel.toString())) continue
            val label = tekstMetLinks.subSequence(tekstMetLinks.getSpanStart(span),tekstMetLinks.getSpanEnd(span)).toString().trim()
            links[doel.toString()] = label.ifEmpty { doel.host }
        }
        if (links.isNotEmpty()) knoppen.addView(actieKnop("Links", "artikel_links"),0,knopMarge())
        for (b in Artikeltekst.blokken(html)) when (b) {
            is Blok.Kop -> kolom.addView(schaal(TextView(this).apply {
                inhoud(); text = Html.fromHtml(b.html, Html.FROM_HTML_MODE_COMPACT).trim(); setTextColor(Kleur.TEKST); typeface = Typeface.create(resources.getFont(R.font.archivonarrow), Typeface.BOLD)
            }, 19f), marge(top = 18, onder = 8))
            is Blok.Alinea -> kolom.addView(schaal(TextView(this).apply {
                inhoud(); text = Html.fromHtml(b.html, Html.FROM_HTML_MODE_COMPACT).trim(); setTextColor(Kleur.TEKST); setLineSpacing(0f, 1.3f)
                setLinkTextColor(Kleur.GOUD)
            }, 15f), marge(onder = 14))
            is Blok.Beeld -> kolom.addView(plaatje(b.url), marge(top = 6, onder = 18))
            is Blok.Video -> knoppen.addView(actieKnop("▶ Video uit de tekst", "artikel_video", { mapOf("yt" to b.ytId) }), 0, knopMarge())
        }
        // The article's own video (a gamekings.tv episode or a Vault video on the page): our player.
        if (Site.CAT_VIDEOS in a.categorieen || a.premium) {
            val k = actieKnop("▶ Bekijk de video", "artikel_video")
            knoppen.addView(k, 0, knopMarge()); k.requestFocus()
        }
    }

    private fun plaatje(u: String) = ImageView(this).apply {
        adjustViewBounds = true; scaleType = ImageView.ScaleType.FIT_START
        plaatjes.laad(u, this, dp(660))
    }

    private fun marge(top: Int = 0, onder: Int = 0) = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        .apply { topMargin = dp(top); bottomMargin = dp(onder) }

    private fun knopMarge() = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { rightMargin = dp(12) }

    /** API "artikel_video": a YouTube embed from the text, or the article's own video. */
    fun video(yt: String) {
        if (yt.isNotEmpty()) { Spelers.open(this, yt, titel, 0); return }
        val a = aflevering ?: throw ActieFout("Het artikel is nog niet geladen.")
        speel(a, Kijkgeheugen(this))
    }

    private inner class Klant : WebViewClient() {
        /** Called off the main thread for every request of the page. */
        override fun shouldInterceptRequest(view: WebView, req: WebResourceRequest): WebResourceResponse? =
            Reclame.vervanging(req.url.toString())?.let {
                WebResourceResponse("application/javascript", "utf-8", it.byteInputStream())
            }

        override fun onPageStarted(view: WebView, u: String, favicon: Bitmap?) { if (u != url) logI("artikel: achtergrond navigatie $u") }

        override fun onPageFinished(view: WebView, u: String) {
            if (geladenNa < 0 && startMs > 0) { geladenNa = SystemClock.elapsedRealtime() - startMs; logI("artikel: achtergrond-pageload ${geladenNa} ms $u") }
        }

        /** Server redirects of the one visit are fine; the page navigating by itself (scripts) is not followed. */
        override fun shouldOverrideUrlLoading(view: WebView, req: WebResourceRequest): Boolean = !req.isRedirect
    }

    override fun dispatchKeyEvent(e: KeyEvent): Boolean {
        if (e.action != KeyEvent.ACTION_DOWN) return super.dispatchKeyEvent(e)
        val stap = (rol.height * 0.4f).toInt()
        when (e.keyCode) {
            KeyEvent.KEYCODE_DPAD_DOWN -> { rol.smoothScrollBy(0, stap); return true }
            KeyEvent.KEYCODE_DPAD_UP -> { rol.smoothScrollBy(0, -stap); return true }
            KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> { rol.pageScroll(View.FOCUS_DOWN); return true }
            KeyEvent.KEYCODE_MEDIA_REWIND -> { rol.pageScroll(View.FOCUS_UP); return true }
            KeyEvent.KEYCODE_CHANNEL_UP, KeyEvent.KEYCODE_PAGE_UP -> { zoomStap(+10); return true }
            KeyEvent.KEYCODE_CHANNEL_DOWN, KeyEvent.KEYCODE_PAGE_DOWN -> { zoomStap(-10); return true }
        }
        return super.dispatchKeyEvent(e)
    }

    private fun zoomStap(d: Int) {
        val v = Voorkeuren(this)
        v.artikelZoom = (v.artikelZoom + d).coerceIn(80, 220)
        teksten.forEach { (t, basis) -> t.textSize = basis * zoom() }
    }

    /** The "read on your phone" QR, as a button at the bottom. */
    fun qr() = startActivity(Paneel.intent(this, titel.ifEmpty { "Artikel" }, listOf("Scan om het artikel op je telefoon te lezen."), url))

    override fun onPause() { if (::web.isInitialized) { web.onPause(); val cm = CookieManager.getInstance(); (application as GamekingsApp).achtergrond.execute { cm.flush() } }; super.onPause() }
    override fun onResume() { super.onResume(); if (::web.isInitialized) web.onResume() }

    override fun onDestroy() {
        if (Uitvoer.artikel === this) Uitvoer.artikel = null
        if (::web.isInitialized) { web.stopLoading(); (web.parent as? ViewGroup)?.removeView(web); web.destroy() }
        plaatjes.close()
        super.onDestroy()
    }

    companion object {
        fun intent(ctx: Context, url: String, titel: String): Intent =
            Intent(ctx, ArtikelActivity::class.java).putExtra("url", url).putExtra("titel", titel)

        /** WebView's own user agent as a normal Chrome on Android: drop the "; wv" marker and the "Version/4.0" token. */
        fun browserAgent(ua: String): String = ua.replace("; wv)", ")").replace(Regex("""Version/\d+(\.\d+)*\s+"""), "")
    }
}
