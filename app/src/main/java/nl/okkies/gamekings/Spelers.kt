package nl.okkies.gamekings

import android.annotation.SuppressLint
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.KeyEvent
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.widget.FrameLayout
import org.json.JSONObject

/** A player that can open a YouTube link: the YouTube app, another installed app or the app itself. */
data class Speler(val pakket: String, val naam: String)

/**
 * Player choice. The list comes from the tv itself: apps whose intent filter names
 * youtube.com for a watch link. Browsers and the framework browser stub answer every https link without naming the
 * host, so they drop out. No block list: every app that opens YouTube links may be chosen. "in_app" = the official
 * YouTube IFrame player in a WebView (no own extractor). Every YouTube source (Vault, Nerd Culture, live, links in
 * articles) goes through [open].
 *
 * We do not assume YouTube Premium: in the public build there is no silent default. The first YouTube video asks
 * which player, with neutral labels and In de app always among them. The own build keeps the YouTube app.
 */
fun spelerKeuze(eigen:Boolean, opgeslagen:String, gevraagd:Boolean, verdwenen:Boolean):String? = when {
    verdwenen -> "youtube"
    eigen -> opgeslagen.ifEmpty { "youtube" }
    gevraagd && opgeslagen.isNotEmpty() -> opgeslagen
    else -> null
}

object Spelers {
    const val YOUTUBE_TV = "com.google.android.youtube.tv"
    private const val PROEF = "https://www.youtube.com/watch?v=dQw4w9WgXcQ"

    /** Title of the setting and its list. */
    const val TITEL = "YouTube-video's afspelen met"
    /** The one factual line at the choice. */
    const val RECLAME = "In de YouTube-app zie je reclame, tenzij je YouTube Premium hebt."
    /** The line under the list in Instellingen. */
    const val ZELF_KIEZEN = "Geen YouTube Premium? Kies een andere YouTube-app die je zelf hebt geïnstalleerd, of In de app."

    fun opties(ctx: Context): List<Speler> {
        val pm = ctx.packageManager
        val i = Intent(Intent.ACTION_VIEW, Uri.parse(PROEF)).addCategory(Intent.CATEGORY_BROWSABLE)
        @Suppress("DEPRECATION")
        val lijst = pm.queryIntentActivities(i, PackageManager.GET_RESOLVED_FILTER or PackageManager.MATCH_ALL)
        return lijst.filter { r ->
            val info = r.activityInfo
            info.exported && info.enabled && info.applicationInfo.enabled && info.packageName != ctx.packageName &&
                (info.packageName == YOUTUBE_TV || r.filter?.hasDataAuthority(i.data!!) == true)
        }.map { Speler(it.activityInfo.packageName, it.activityInfo.applicationInfo.loadLabel(pm).toString().trim()) }
            .filter { speler -> speler.naam.isNotBlank() && Taal.TALEN.none { taal -> speler.naam.equals(vertaal(taal, "Geen"), ignoreCase = true) } }
            .distinctBy { it.pakket }
            .sortedBy { if (it.pakket == YOUTUBE_TV) 0 else 1 }
    }

    /**
     * Every choice as (value for zet_speler, label): the YouTube app when it is installed (or already chosen), each
     * other app under its own name, and In de app. Neutral labels, no default, no recommendation.
     */
    fun keuzes(ctx: Context, nu: String = Voorkeuren(ctx).speler): List<Pair<String, String>> {
        val o = opties(ctx)
        val yt = o.any { it.pakket == YOUTUBE_TV } || nu == "youtube"
        return (if (yt) listOf("youtube" to "YouTube-app") else emptyList()) +
            o.filter { it.pakket != YOUTUBE_TV }.sortedBy { it.naam.lowercase() }.map { it.pakket to it.naam } +
            listOf("in_app" to "In de app")
    }

    /** Label of the current choice, for the settings row. */
    fun naam(ctx: Context, keuze: String): String = when (keuze) {
        "" -> if (BuildConfig.EIGEN_BUILD) "YouTube-app" else "Nog niet gekozen"
        "youtube" -> "YouTube-app"
        "in_app" -> "In de app"
        else -> opties(ctx).firstOrNull { it.pakket == keuze }?.naam ?: "Niet meer op deze tv"
    }

    // ── first choice: own private prefs, so Voorkeuren/Opslag stay as they are

    private fun keuzePrefs(ctx: Context) = ctx.getSharedPreferences("speler_keuze", Context.MODE_PRIVATE)

    /** The viewer chose a player (question or Instellingen); from now on we only ask again when that app is gone. */
    fun gekozen(ctx: Context) { keuzePrefs(ctx).edit().putBoolean("gevraagd", true).apply() }

    /** True when [keuze] is an app that is no longer on this tv. */
    fun weg(ctx: Context, keuze: String) =
        keuze.isNotEmpty() && keuze !in Catalogus.SPELERS_VAST && opties(ctx).none { it.pakket == keuze }

    /** The player [open] uses now, or null when the viewer has to choose first. */
    private fun keuze(ctx: Context): String? {
        val v = Voorkeuren(ctx)
        val p = keuzePrefs(ctx)
        // From 0.3.2: an explicit choice other than the old default counts as asked; "youtube" may have been chosen silently.
        if (!p.contains("gevraagd")) p.edit().putBoolean("gevraagd", v.spelerGevraagd && v.speler.isNotEmpty() && v.speler != "youtube").apply()
        val k = v.speler
        return spelerKeuze(BuildConfig.EIGEN_BUILD,k,p.getBoolean("gevraagd",false),weg(ctx,k))
    }

    /** Kept for the start screen (HoofdActivity): the question now comes with the first YouTube video, not at start. */
    fun vraagAlsNodig(a: Activity) { keuze(a) }

    /** Opens a YouTube video with the chosen player; asks first when there is no choice yet or the chosen app is gone. */
    fun open(a: Activity, ytId: String, titel: String, startS: Long, extern: Boolean = false) {
        val k = if (extern) "youtube" else keuze(a) ?: run {
            a.startActivity(Intent(a, SpelerKeuzeActivity::class.java).putExtra("yt", ytId).putExtra("titel", titel)
                .putExtra("start", startS).putExtra("id", a.intent.getLongExtra("id", 0)).putExtra("link", a.intent.getStringExtra("link")))
            return
        }
        if (!extern && k=="youtube" && weg(a,Voorkeuren(a).speler)) meldEenKeer(a,Voorkeuren(a).speler)
        val url = "https://www.youtube.com/watch?v=$ytId" + if (startS > 0) "&t=${startS}s" else ""
        when (k) {
            "in_app" -> a.startActivity(Intent(a, YtSpelerActivity::class.java).putExtra("yt", ytId).putExtra("titel", titel).putExtra("start", startS)
                .putExtra("post",a.intent.getLongExtra("id",0)).putExtra("link",a.intent.getStringExtra("link")))
            "youtube" -> openPakket(a, url, YOUTUBE_TV)
            else -> if (!openPakket(a, url, k)) { meldEenKeer(a, k); openPakket(a, url, YOUTUBE_TV) }
        }
    }

    /** A chosen app that does not start: the YouTube app takes over, and we say so once per app. */
    private fun meldEenKeer(a: Activity, pakket: String) {
        val p = keuzePrefs(a)
        if (p.getBoolean("gemeld_$pakket", false)) return
        p.edit().putBoolean("gemeld_$pakket", true).apply()
        val naam = opties(a).firstOrNull { it.pakket == pakket }?.naam ?: pakket
        android.widget.Toast.makeText(a, vertaal(Voorkeuren(a).taal, "$naam startte niet. De video opent nu in de YouTube-app."),
            android.widget.Toast.LENGTH_LONG).show()
        logW("speler $pakket startte niet, terug naar youtube")
    }

    private fun openPakket(a: Activity, url: String, pakket: String): Boolean = try {
        a.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).setPackage(pakket)); logI("youtube via $pakket"); true
    } catch (_: SecurityException) {
        if(pakket==YOUTUBE_TV) openUrl(a,url)
        false
    } catch (_: ActivityNotFoundException) {
        if (pakket == YOUTUBE_TV) openUrl(a, url)
        false
    }

    fun openUrl(a: Activity, url: String) {
        try { a.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
        catch (_: ActivityNotFoundException) { android.widget.Toast.makeText(a, vertaal(Voorkeuren(a).taal, "Geen app op deze tv die dit kan openen."), android.widget.Toast.LENGTH_LONG).show() }
    }
}

/**
 * The question "YouTube-video's afspelen met" as a list with all options (like the Android TV settings):
 * the current one ticked, OK chooses, Terug closes. Started by [Spelers.open] with the waiting video in the extras
 * (then that video starts right after the choice), or from the action speler_kiezen without one.
 */
class SpelerKeuzeActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val v = Voorkeuren(this)
        val wortel = android.widget.LinearLayout(this).apply {
            orientation = android.widget.LinearLayout.VERTICAL; setBackgroundColor(Kleur.ACHTERGROND); setPadding(dp(96), dp(56), dp(96), dp(40))
        }
        wortel.addView(kop(Spelers.TITEL, 26f))
        val uitleg = listOfNotNull(if (Spelers.weg(this, v.speler)) "De app die je koos staat niet meer op deze tv." else null,
            "Geldt voor alle YouTube-video's in de app. Later wijzigen kan bij Instellingen → Afspelen.").joinToString("\n")
        wortel.addView(tekst(uitleg, 15f).apply { setPadding(0, dp(8), 0, dp(18)) })
        val lijst = android.widget.LinearLayout(this).apply { orientation = android.widget.LinearLayout.VERTICAL }
        var eerste: android.view.View? = null
        Spelers.keuzes(this).forEach { (sleutel, naam) ->
            val huidig = sleutel == v.speler
            val rij = actieRij(if (huidig) "✓  $naam" else naam, "", actieKnop(naam, "zet_speler", { mapOf("speler" to sleutel) }) { gekozen() },submenu=false)
            lijst.addView(rij, android.widget.LinearLayout.LayoutParams(dp(620), ViewGroup.LayoutParams.WRAP_CONTENT))
            if (eerste == null || huidig) eerste = rij
        }
        wortel.addView(lijst)
        wortel.addView(tekst(Spelers.RECLAME, 13f).apply { setPadding(dp(18), dp(16), 0, 0) })
        setContentView(android.widget.ScrollView(this).apply { addView(wortel) })
        eerste?.requestFocus()
    }

    private fun gekozen() {
        Spelers.gekozen(this)
        val yt = intent.getStringExtra("yt")
        if (yt != null) Spelers.open(this, yt, intent.getStringExtra("titel").orEmpty(), intent.getLongExtra("start", 0L))
        finish()
    }

    // Terug = no choice: nothing plays, and the next YouTube video asks again.
}

/**
 * "In de app": the official YouTube IFrame player in a WebView. Rules followed (YouTube Required
 * Minimum Functionality, checked 20-12-2026): full-size player, nothing drawn over it, identified with a base URL,
 * the player's own controls. Embedding blocked (error 101/150/153) → the YouTube app takes over.
 */
class YtSpelerActivity : Activity(), Bedienbaar {
    private lateinit var web: WebView
    private val hoofd = Handler(Looper.getMainLooper())
    @Volatile private var posMs = 0L
    @Volatile private var duurMs = 0L
    @Volatile private var speelt = false
    private var ytId = ""
    private var titel = ""

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ytId = intent.getStringExtra("yt").orEmpty()
        if(!ytId.matches(Regex("[A-Za-z0-9_-]{11}"))) { finish(); return }
        titel = intent.getStringExtra("titel").orEmpty()
        val id = Ontleden.vaultId(ytId)
        val kijk = Kijkgeheugen(this)
        val start = Ontleden.startSeconden(if (intent.hasExtra("start")) intent.getLongExtra("start",0L) else null,
            kijk.positie(id),kijk.duur(id))
        posMs = start * 1000
        web = WebView(this).apply {
            setBackgroundColor(Color.BLACK)
            setDefaultFocusHighlightEnabled(false)
            pointerIcon=android.view.PointerIcon.getSystemIcon(context,android.view.PointerIcon.TYPE_NULL)
            settings.javaScriptEnabled = true
            settings.mediaPlaybackRequiresUserGesture = false
            webChromeClient = WebChromeClient()
            addJavascriptInterface(Brug(), "Gk")
        }
        setContentView(FrameLayout(this).apply { addView(web, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)) })
        reacties=ReactieVak(this,web,intent.getLongExtra("post",0),intent.getStringExtra("link") ?: "https://www.youtube.com/watch?v=$ytId").also { it.plaats() }
        val html = """<!doctype html><html><head><meta name="viewport" content="width=device-width,initial-scale=1">
            <style>html,body{margin:0;height:100%;background:#000;overflow:hidden}#p{width:100%;height:100%}</style></head>
            <body><div id="p"></div><script src="https://www.youtube.com/iframe_api"></script><script>
            var p;function onYouTubeIframeAPIReady(){p=new YT.Player('p',{width:'100%',height:'100%',videoId:'$ytId',
            playerVars:{autoplay:1,start:$start,controls:1,rel:0,playsinline:1,origin:'https://nl.okkies.gamekings'},
            events:{onReady:function(e){Gk.klaar();e.target.playVideo();},onStateChange:function(e){Gk.staat(e.data)},
            onError:function(e){Gk.fout(e.data)}}});setInterval(function(){if(p&&p.getCurrentTime){Gk.tijd(p.getCurrentTime(),p.getDuration())}},2000)}
            </script></body></html>"""
        hoofd.postDelayed(timeout,15000)
        web.loadDataWithBaseURL("https://nl.okkies.gamekings/", html, "text/html", "utf-8", null)
        Uitvoer.speler = this
        logI("in-app youtube $ytId vanaf ${start}s")
    }

    @Volatile private var afgesloten = false
    private var mislukt = false
    private val timeout = Runnable { uitwijk() }

    private fun uitwijk() {
        if (afgesloten || isFinishing || isDestroyed || mislukt) return
        mislukt = true
        hoofd.removeCallbacks(timeout)
        web.stopLoading()
        web.onPause()
        setContentView(android.widget.LinearLayout(this).apply {
            orientation = android.widget.LinearLayout.VERTICAL
            gravity = android.view.Gravity.CENTER
            setBackgroundColor(Kleur.ACHTERGROND)
            addView(kop("De video kon niet laden"))
            addView(actieKnop("Open in YouTube","youtube_extern"))
            addView(actieKnop("Terug","terug"))
        })
    }

    fun extern() {
        if (!mislukt || afgesloten || isFinishing || !hasWindowFocus()) return
        Spelers.open(this,ytId,titel,posMs/1000,extern=true)
        finish()
    }

    inner class Brug {
        @JavascriptInterface fun klaar() { hoofd.removeCallbacks(timeout) }
        @JavascriptInterface fun staat(s: Int) { speelt = s == 1; if (s == 0 && !afgesloten) hoofd.post { if (!mislukt && !afgesloten) { bewaar(); finish() } } }
        @JavascriptInterface fun tijd(t: Double, d: Double) { posMs = (t * 1000).toLong(); duurMs = (d * 1000).toLong() }
        @JavascriptInterface fun fout(c: Int) { if (!afgesloten) hoofd.post { uitwijk() } }
    }

    private fun js(code: String) = web.evaluateJavascript("if(p){$code}", null)

    private fun bewaar() { if (duurMs > 0) Kijkgeheugen(this).bewaar(Ontleden.vaultId(ytId), posMs, duurMs) }

    override fun status(): JSONObject = JSONObject().put("speelt", speelt).put("item", "yt:$ytId").put("titel", titel)
        .put("positie_ms", posMs).put("duur_ms", duurMs).put("speler", "in_app")
    override fun pauze() = js("p.pauseVideo()")
    override fun verder() = js("p.playVideo()")
    override fun wissel() = if (speelt) pauze() else verder()
    override fun stop() { bewaar(); finish() }
    override fun spoel(ms: Long) = js("p.seekTo(p.getCurrentTime()+${ms / 1000.0},true)")
    override fun gaNaar(ms: Long) = js("p.seekTo(${ms / 1000.0},true)")

    fun koppel()=reacties.koppel()
    private lateinit var reacties:ReactieVak
    private var bedienen=false
    override fun onBackPressed() { if(!reacties.sluit()) super.onBackPressed() }
    override fun dispatchKeyEvent(e: KeyEvent): Boolean {
        if(!mislukt) {
            if(bedienen) {
                if(e.keyCode==KeyEvent.KEYCODE_BACK) {
                    if(e.action==KeyEvent.ACTION_UP) { bedienen=false; web.clearFocus() }
                    return true
                }
                val code=when(e.keyCode) {
                    KeyEvent.KEYCODE_DPAD_CENTER -> KeyEvent.KEYCODE_ENTER
                    KeyEvent.KEYCODE_DPAD_LEFT,KeyEvent.KEYCODE_DPAD_RIGHT -> KeyEvent.KEYCODE_TAB
                    else -> e.keyCode
                }
                val meta=if(e.keyCode==KeyEvent.KEYCODE_DPAD_LEFT) KeyEvent.META_SHIFT_ON else e.metaState
                web.dispatchKeyEvent(KeyEvent(e.downTime,e.eventTime,e.action,code,e.repeatCount,meta))
                return true
            }
            reacties.toets(e)?.let { return it || super.dispatchKeyEvent(e) }
            if(e.keyCode==KeyEvent.KEYCODE_DPAD_UP || e.keyCode==KeyEvent.KEYCODE_MENU) {
                if(e.action==KeyEvent.ACTION_UP) {
                    bedienen=true
                    web.requestFocus()
                    web.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN,KeyEvent.KEYCODE_TAB))
                    web.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP,KeyEvent.KEYCODE_TAB))
                    android.widget.Toast.makeText(this,"← →  YouTube   ·   OK  kiezen   ·   Terug  sluiten   ·   ↓  reacties na sluiten",android.widget.Toast.LENGTH_LONG).show()
                }
                return true
            }
        }
        if (mislukt || e.action != KeyEvent.ACTION_DOWN) return super.dispatchKeyEvent(e)
        val stap = Voorkeuren(this).spoelstap * 1000L
        when (e.keyCode) {
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> { if (e.repeatCount == 0) wissel(); return true }
            KeyEvent.KEYCODE_MEDIA_PLAY -> { verder(); return true }
            KeyEvent.KEYCODE_MEDIA_PAUSE -> { pauze(); return true }
            KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_MEDIA_REWIND -> { spoel(-stap); return true }
            KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> { spoel(stap); return true }
        }
        return super.dispatchKeyEvent(e)
    }

    override fun onStop() { afgesloten = true; hoofd.removeCallbacksAndMessages(null); super.onStop(); bewaar(); if (!isChangingConfigurations) finish() }

    override fun onDestroy() {
        if (Uitvoer.speler === this) Uitvoer.speler = null
        afgesloten = true
        hoofd.removeCallbacksAndMessages(null)
        if(!::web.isInitialized) { super.onDestroy(); return }
        (web.parent as? ViewGroup)?.removeView(web)
        web.removeJavascriptInterface("Gk")
        web.destroy()
        super.onDestroy()
    }
}
