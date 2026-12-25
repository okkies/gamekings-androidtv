package nl.okkies.gamekings

import android.app.Activity
import android.app.Application
import android.os.Build
import android.os.Bundle
import android.util.Log
import java.io.File
import java.lang.ref.WeakReference
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors

/**
 * The app: one [Site] (with its login cookies), one [Index] client, a background worker, the log book with the
 * crash catcher, the current activity for actions, and the local API when paired.
 */
class GamekingsApp : Application() {
    @Volatile var site = Site { Inlog(this).lees() }
        private set
    private val wijziging = AccountWissel()
    private val hoofd = android.os.Handler(android.os.Looper.getMainLooper())

    /** Network validation happens in a disposable session. Only the newest request may commit. */
    fun wissel(gegevens: Pair<String,String>?) {
        wijziging.voerUit({
            Site { Inlog(this).lees() }.also { kandidaat ->
                if (gegevens != null) {
                    require(gegevens.first.isNotBlank() && gegevens.second.isNotEmpty())
                    kandidaat.inloggen(gegevens)
                }
            }
        }) { nieuw ->
            val kluis = Inlog(this)
            if (gegevens == null) kluis.wis() else kluis.zet(gegevens.first,gegevens.second)
            site = nieuw
            hoofd.post {
                if (site !== nieuw) return@post
                Uitvoer.artikel?.sluitOudeSessie(nieuw)
                // A TV without a working WebView has nothing to clear, and can still log in and out.
                runCatching {
                    val cm = android.webkit.CookieManager.getInstance()
                    android.webkit.WebStorage.getInstance().deleteAllData()
                    cm.removeAllCookies { achtergrond.execute { cm.flush() } }
                }
            }
        }
    }
    val index: Index by lazy { val i = Inlog(this); Index { i.index() } }
    val achtergrond = Executors.newFixedThreadPool(2)
    private var huidige: WeakReference<Activity>? = null
    var product: android.graphics.Bitmap? = null
    var lokaleApi: LokaleApi? = null

    @Volatile private var adres: IndexAdres? = null
    fun verversIndex() { adres = Inlog(this).index() }
    fun indexAdres(): IndexAdres? = adres
    fun activiteit(): Activity? = huidige?.get()?.takeIf { !it.isFinishing && !it.isDestroyed }

    override fun onCreate() {
        super.onCreate()
        Logboek.start(this)
        val vorige = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e ->
            Logboek.crash(t, e)
            vorige?.uncaughtException(t, e)
        }
        registerActivityLifecycleCallbacks(object : ActivityLifecycleCallbacks {
            override fun onActivityResumed(a: Activity) { huidige = WeakReference(a); Logboek.regel("scherm ${a.javaClass.simpleName}") }
            override fun onActivityCreated(a: Activity, b: Bundle?) { Schermtaal(a).start(); if (BuildConfig.EIGEN_BUILD) Geheim.luister(a) }
            override fun onActivityStarted(a: Activity) { zichtbaar++ }
            override fun onActivityPaused(a: Activity) { if (huidige?.get() === a) huidige = null }
            override fun onActivityStopped(a: Activity) { if (--zichtbaar <= 0) { zichtbaar = 0; Iconen.ruimOp(this@GamekingsApp) } }
            override fun onActivitySaveInstanceState(a: Activity, b: Bundle) {}
            override fun onActivityDestroyed(a: Activity) {}
        })
        verversIndex()
        if (Inlog(this).apiTokens().isNotEmpty()) startApi()
        Iconen.herstel(this)
    }

    /** Activities of this app that are started (on screen); 0 = the app is in the background. */
    @Volatile private var zichtbaar = 0
    fun inBeeld() = zichtbaar > 0

    /** start() does nothing while it listens, and tries again when an earlier bind failed. */
    fun startApi(): LokaleApi = (lokaleApi ?: LokaleApi(this).also { lokaleApi = it }).also { it.start() }
    fun stopApiZonderKoppeling() { if (Inlog(this).apiTokens().isEmpty()) stopApi() }
    fun stopApi() { lokaleApi?.stop(); lokaleApi = null }
}

/**
 * The app's own log book: a small ring file next to logcat, with secrets masked before they are
 * written. A crash is written to the same file, so the next start can share it through Diagnose.
 */
object Logboek {
    private var bestand: File? = null
    private val tijd = SimpleDateFormat("dd-MM HH:mm:ss", Locale.ROOT)
    private const val MAX = 256 * 1024

    fun start(app: Application) {
        bestand = File(app.filesDir, "logboek.txt")
        regel("start ${versie(app)} op ${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE}")
    }

    fun versie(app: Application): String = "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})"

    /**
     * Masks what looks like a secret: tokens, passwords, API keys, cookies, stream urls with keys. After a password,
     * cookie or authorization header the rest of the line goes, because a value may contain spaces.
     */
    fun masker(t: String): String = t
        .replace(Regex("(?i)\\b(set-cookie|cookie|authorization)\\b([\"']?\\s*[:=]\\s*).+"), "$1$2***")
        .replace(Regex("(?i)(wachtwoord|password|passwd|pwd)([\"']?\\s*[:=]\\s*).+"), "$1$2***")
        .replace(Regex("(?i)\\b(bearer|basic)\\s+[A-Za-z0-9._~+/=-]{6,}"), "$1 ***")
        .replace(Regex("(?i)([a-z0-9_-]*(?:token|secret|sleutel|api[_-]?key)|\\bkey)([\"']?\\s*[:=]\\s*[\"']?)[^\\s\"'&,}]+"), "$1$2***")
        .replace(Regex("\\b[a-fA-F0-9]{32}:[A-Za-z0-9_-]{20,}"), "***")
        .replace(Regex("\\b(AIza[A-Za-z0-9_-]{20,}|AQ\\.[A-Za-z0-9_-]{20,}|ya29\\.[A-Za-z0-9_-]+)"), "***")
        .replace(Regex("(?i)wordpress_logged_in_[^=;\\s]*=[^;\\s]+"), "wordpress_logged_in_***")
        .replace(Regex("https?://cdn[^\\s\"']*"), "<stream-url>")

    @Synchronized
    fun regel(t: String) {
        val f = bestand ?: return
        runCatching {
            if (f.length() > MAX) { val oud = f.readText(); f.writeText(oud.takeLast(MAX / 2)) }
            f.appendText("${tijd.format(Date())} ${masker(t)}\n")
        }
    }

    fun crash(t: Thread, e: Throwable) {
        regel("CRASH in ${t.name}: ${Log.getStackTraceString(e).take(4000)}")
    }

    fun tekst(): String = bestand?.takeIf { it.exists() }?.readText().orEmpty()
}

/** Log to logcat and to the log book in one go. */
fun logI(t: String) { val m = Logboek.masker(t); Log.i(LOG, m); Logboek.regel(m) }
fun logW(t: String) { val m = Logboek.masker(t); Log.w(LOG, m); Logboek.regel("WAARSCHUWING $m") }


/** Keep only the latest login attempt. Never hold a lock during the network call. */
class AccountWissel {
    private var nummer = 0L
    fun <T> voerUit(test: () -> T, bewaar: (T) -> Unit) {
        val poging = synchronized(this) { ++nummer }
        val resultaat = test()
        synchronized(this) {
            if (poging != nummer) throw ActieFout("Account is intussen gewijzigd.")
            bewaar(resultaat)
        }
    }
}

/** Titles, user input, article text and comments bypass UI translation. */
fun <V:android.view.View> V.inhoud():V = apply { setTag(R.id.brontekst,true) }

class Schermtaal(private val a:Activity) {
    private val v = Voorkeuren(a)
    private val gezien=java.util.WeakHashMap<android.widget.TextView,Pair<String,String>>()
    private var taal=v.taal
    fun start() {
        val root=a.window.decorView
        root.viewTreeObserver.addOnGlobalLayoutListener {
            if(!a.isDestroyed) {
                val nu=v.taal
                if(nu!="nl" || taal!=nu) pasAan(root,nu)
                taal=nu
            }
        }
    }
    private fun pasAan(view:android.view.View,nu:String) {
        if(view.getTag(R.id.brontekst)==true) return
        when(view) {
            is android.widget.EditText -> {
                val hint=view.hint?.toString() ?: return
                val om=vertaal(nu,hint)
                if(hint!=om) view.hint=om
            }
            is android.widget.TextView -> {
                val bron=view.text.toString()
                val oud=gezien[view]
                if(oud?.second==bron && taal==nu) return
                val nl=if(oud!=null && oud.second==bron) oud.first else bron
                val nieuw=vertaal(nu,nl)
                gezien[view]=nl to nieuw
                if(nieuw!=bron) view.text=nieuw
            }
            is android.view.ViewGroup -> for(i in 0 until view.childCount) pasAan(view.getChildAt(i),nu)
        }
    }
}
