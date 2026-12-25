package nl.okkies.gamekings

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.net.ConnectivityManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.URL
import java.security.MessageDigest
import java.security.SecureRandom
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit

/**
 * In-app updater: latest.json from the optional index service (off without one). The new APK must carry the same
 * signing key, so Android accepts it as an update; one tap "Installeren" (installing silently would need root).
 */
object Updater {
    @Volatile private var laatste: JSONObject? = null

    private fun eigenCode(ctx: Context) = BuildConfig.VERSION_CODE.toLong()
    private fun cache(app: GamekingsApp) = app.getSharedPreferences("updates", Context.MODE_PRIVATE)
    fun beschikbaar(app: GamekingsApp) = cache(app).getLong("code", 0) > eigenCode(app)

    /**
     * The status, in the same words in Instellingen → Updates and in the update notice:
     * "Je hebt de nieuwste" or "0.3.3 staat klaar" (plus the cases where we could not look).
     */
    fun staat(app: GamekingsApp): String {
        val p = cache(app)
        return when {
            !app.index.ingesteld() -> "Deze versie zoekt niet zelf naar updates"
            p.getBoolean("fout", false) -> "Zoeken naar updates lukte niet"
            p.getLong("tijd", 0) == 0L -> "Nog niet gezocht naar updates"
            beschikbaar(app) -> klaarTekst(p.getString("naam", "").orEmpty())
            else -> "Je hebt de nieuwste"
        }
    }

    private fun klaarTekst(versie: String) = "$versie staat klaar"

    /** "Laatst gezocht 20-12 18:00", or empty when we never looked. */
    fun gezocht(app: GamekingsApp): String {
        val tijd = cache(app).getLong("tijd", 0).takeIf { it > 0 } ?: return ""
        return "Laatst gezocht ${android.text.format.DateFormat.format("dd-MM HH:mm", tijd)}"
    }

    /** The newer release, or null when this is the newest (or the index cannot be reached). */
    @Synchronized fun controleer(app: GamekingsApp): JSONObject? {
        val l = try {
            app.index.latest().also { require(it.getLong("versionCode") > 0 && it.getString("versionName").isNotBlank()) }
        } catch (e: Exception) {
            laatste = null
            cache(app).edit().clear().putBoolean("fout", true).apply()
            throw e
        }
        val nu = System.currentTimeMillis()
        Voorkeuren(app).laatsteUpdateCheck = nu
        cache(app).edit().clear().putLong("tijd", nu).putLong("code", l.getLong("versionCode"))
            .putString("naam", l.getString("versionName")).apply()
        laatste = l.takeIf { it.getLong("versionCode") > eigenCode(app) }
        val nieuwer = l.optLong("versionCode") > eigenCode(app)
        logI("update-check: index ${l.optString("versionName")} (${l.optLong("versionCode")}), hier ${Logboek.versie(app)}")
        return if (nieuwer) l else null
    }

    /** Automatic check at start: at most once a day, only with the setting on and an index configured. */
    private val bezig = java.util.concurrent.atomic.AtomicBoolean()
    fun misschien(app: GamekingsApp, klaar: () -> Unit = {}) {
        val nu = System.currentTimeMillis()
        val p = cache(app)
        if (!Voorkeuren(app).autoUpdate || !app.index.ingesteld() ||
            nu - p.getLong("tijd", 0) in 0L until 86400000L ||
            nu - p.getLong("poging", 0) in 0L until 60000L || !bezig.compareAndSet(false,true)) return
        app.achtergrond.execute {
            try { runCatching { controleer(app) }.onFailure { p.edit().putLong("poging", nu).apply() } }
            finally {
                bezig.set(false)
                android.os.Handler(android.os.Looper.getMainLooper()).post(klaar)
            }
        }
    }

    fun paneel(ctx: Context, u: JSONObject): Intent {
        val nieuw = u.optJSONArray("nieuw") ?: JSONArray()
        val mb = String.format(Locale("nl", "NL"), "%.1f MB", u.optLong("grootte") / 1_000_000.0)
        val regels = listOf("Je hebt nu ${BuildConfig.VERSION_NAME}  ·  $mb", "Wat is er nieuw:") +
            (0 until nieuw.length()).map { "•  " + nieuw.optString(it) } +
            listOf("Android vraagt daarna één keer ‘Installeren’. Je kijkstand blijft staan.",
                "Automatisch bijwerken zet je aan of uit bij Instellingen → Over deze app → Updates.")
        return Paneel.intent(ctx, klaarTekst(u.optString("versionName")), regels, null, knoppen = listOf("Nu updaten" to "update_installeren"))
    }

    /** Download, check sha256, hand it to the package installer; Android then asks the user once. */
    fun installeer(app: GamekingsApp) {
        val u = laatste ?: controleer(app) ?: throw ActieFout("Je hebt de nieuwste")
        if (!app.packageManager.canRequestPackageInstalls()) {
            val i = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${app.packageName}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching { app.startActivity(i) }
            throw ActieFout("Sta eerst toe dat Gamekings apps mag installeren (net geopend), en probeer dan opnieuw.")
        }
        val apk = File(app.cacheDir, "update.apk")
        val c = URL(u.getString("apk")).openConnection() as HttpURLConnection
        val md = MessageDigest.getInstance("SHA-256")
        c.connectTimeout = 8000; c.readTimeout = 60_000
        c.inputStream.use { inn -> apk.outputStream().use { uit ->
            val buf = ByteArray(64 * 1024)
            while (true) { val n = inn.read(buf); if (n < 0) break; md.update(buf, 0, n); uit.write(buf, 0, n) }
        } }
        val sha = md.digest().joinToString("") { "%02x".format(it) }
        if (!sha.equals(u.optString("sha256"), true)) { apk.delete(); throw ActieFout("De download klopt niet (controlegetal). Niets geïnstalleerd.") }
        val pi = app.packageManager.packageInstaller
        val sessie = pi.openSession(pi.createSession(PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)))
        sessie.openWrite("gamekings.apk", 0, apk.length()).use { o -> apk.inputStream().use { it.copyTo(o) }; sessie.fsync(o) }
        val terug = PendingIntent.getBroadcast(app, 0, Intent(app, InstallatieOntvanger::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE)
        sessie.commit(terug.intentSender)
        logI("update ${u.optString("versionName")} aangeboden aan de installer")
    }
}

/** The installer's answer: "pending user action" = show Android's own Installeren question. */
class InstallatieOntvanger : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.getIntExtra(PackageInstaller.EXTRA_STATUS, -999)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                @Suppress("DEPRECATION") val vraag = intent.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)
                vraag?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)?.let { context.startActivity(it) }
            }
            PackageInstaller.STATUS_SUCCESS -> logI("update geïnstalleerd")
            else -> {
                logW("installatie mislukt of geannuleerd")
                android.widget.Toast.makeText(context,vertaal(Voorkeuren(context).taal, "Update niet geïnstalleerd. Probeer opnieuw bij Instellingen → Over deze app → Updates."),android.widget.Toast.LENGTH_LONG).show()
            }
        }
    }
}

/** Diagnose export: log book + version/tv/network, masked, shared through the index (QR) or as a file. */
object Diagnose {
    fun tekst(app: GamekingsApp): String {
        val v = Voorkeuren(app)
        val cm = app.getSystemService(ConnectivityManager::class.java)
        val net = cm?.getNetworkCapabilities(cm.activeNetwork)?.toString()?.take(300) ?: "geen netwerk"
        val ip = runCatching { NetworkInterface.getNetworkInterfaces().toList().flatMap { it.inetAddresses.toList() }
            .filter { !it.isLoopbackAddress && it.address.size == 4 }.joinToString { it.hostAddress ?: "" } }.getOrDefault("?")
        val index = app.index.ingesteld()
        val indexOk = if (index) runCatching { URL(app.index.basis() + "/gezond").openConnection().apply { connectTimeout = 3000 }.getInputStream().close(); "bereikbaar" }.getOrElse { "niet bereikbaar: ${it.javaClass.simpleName}" } else "niet ingesteld"
        val kop = buildString {
            appendLine("Gamekings voor Android TV — diagnose ${SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.ROOT).format(Date())}")
            appendLine("versie: ${Logboek.versie(app)}  eigen build: ${BuildConfig.EIGEN_BUILD}")
            appendLine("tv: ${Build.MANUFACTURER} ${Build.MODEL} (${Build.DEVICE}), Android ${Build.VERSION.RELEASE} / SDK ${Build.VERSION.SDK_INT}")
            appendLine("tv-naam: ${app.indexAdres()?.tv ?: "-"}  ip: $ip")
            appendLine("netwerk: $net")
            appendLine("index-dienst: $indexOk")
            appendLine("login ingesteld: ${Inlog(app).gebruiker() != null}  ai-koppeling: ${Inlog(app).apiTokens().isNotEmpty()}")
            appendLine("instellingen: " + InstellingenTabel.RIJEN.joinToString { "${it.sleutel}=${v.waarde(it.sleutel)}" })
            appendLine("spelers op deze tv: " + Spelers.opties(app).joinToString { it.pakket })
            appendLine("── logboek (laatste regels) ──")
        }
        return Logboek.masker(kop + Logboek.tekst().lines().takeLast(400).joinToString("\n"))
    }

    fun deel(app: GamekingsApp): JSONObject = app.index.diag(tekst(app))

    fun bewaar(app: GamekingsApp): File {
        val map = app.getExternalFilesDir(null) ?: app.filesDir
        return File(map, "diagnose-${SimpleDateFormat("yyyyMMdd-HHmm", Locale.ROOT).format(Date())}.txt").apply { writeText(tekst(app)) }
    }
}

/** One pairing code: ten minutes, five wrong guesses, and it works exactly once. */
class Koppelcode(private val nu: () -> Long = System::currentTimeMillis) {
    private val random = SecureRandom()
    private var code: String? = null
    private var tot = 0L
    private var fouten = 0

    @Synchronized fun nieuw(): String {
        val c = "%06d".format(random.nextInt(1_000_000))
        code = c; tot = nu() + 10 * 60_000; fouten = 0
        return c
    }

    @Synchronized fun wissel(gegeven: String): Boolean {
        val c = code ?: return false
        if (nu() > tot) { code = null; return false }
        if (gegeven != c) { if (++fouten >= 5) code = null; return false }
        code = null
        return true
    }
}

/**
 * The app's local API: off until paired. The tv shows a 6-digit code (action ai_koppelcode); a client
 * posts it to /koppel and gets a token. Then it can list and run exactly the actions of [Catalogus] — the same list
 * the buttons use. LAN only (the tv is not reachable from outside), port [POORT]. Schema: docs/openapi.yaml.
 */
class LokaleApi(private val app: GamekingsApp) {
    companion object { const val POORT = 8484 }

    private var server: ServerSocket? = null
    private val code = Koppelcode()
    private val random = SecureRandom()
    /** Own small pool with a short queue: a stuck client can never hold up the app's own work. */
    private val werkers = ThreadPoolExecutor(4, 4, 30, TimeUnit.SECONDS, ArrayBlockingQueue(16)).apply { allowCoreThreadTimeOut(true) }

    fun nieuweCode(): String = code.nieuw()

    fun start() {
        if (server != null) return
        val s = runCatching { ServerSocket().apply { reuseAddress = true; bind(InetSocketAddress(POORT), 16) } }.getOrElse { logW("lokale api start niet: $it"); return }
        server = s
        Thread({
            while (!s.isClosed) {
                val c = runCatching { s.accept() }.getOrNull() ?: break
                runCatching {
                    werkers.execute { runCatching { verwerk(c) }.onFailure { logW("api: ${it.javaClass.simpleName}") }; runCatching { c.close() } }
                }.onFailure { runCatching { c.close() } }   // Queue full: refuse instead of piling up.
            }
        }, "lokale-api").apply { isDaemon = true }.start()
        logI("lokale api luistert op :$POORT")
    }

    fun stop() { runCatching { server?.close() }; server = null; werkers.shutdown() }

    @Volatile var koppeling: SleutelPagina? = null

    fun eigenIp(): String = runCatching {
        NetworkInterface.getNetworkInterfaces().toList().flatMap { it.inetAddresses.toList() }
            .first { !it.isLoopbackAddress && it.address.size == 4 }.hostAddress
    }.getOrNull() ?: ""

    private fun leesRegel(i: InputStream): String {
        val b = StringBuilder()
        while (true) { val c = i.read(); if (c < 0 || c == '\n'.code) break; if (c != '\r'.code) b.append(c.toChar()); if (b.length > 8192) break }
        return b.toString()
    }

    private fun verwerk(c: Socket) {
        c.soTimeout = 15_000
        val inn = c.getInputStream()
        val eerste = leesRegel(inn).split(" ")
        if (eerste.size < 2) return
        val (methode, pad) = eerste[0] to eerste[1].substringBefore('?')
        val koppen = HashMap<String, String>()
        while (true) { val r = leesRegel(inn); if (r.isEmpty()) break; if (koppen.size >= 64) return; r.split(":", limit = 2).takeIf { it.size == 2 }?.let { koppen[it[0].trim().lowercase()] = it[1].trim() } }
        val lengte = koppen["content-length"]?.toIntOrNull()?.coerceIn(0, 64 * 1024) ?: 0
        val body = ByteArray(lengte).also { var n = 0; while (n < lengte) { val r = inn.read(it, n, lengte - n); if (r < 0) break; n += r } }.toString(Charsets.UTF_8)
        if (pad == "/telefoon") {
            val html = koppeling?.antwoord(methode,body)
            val bytes = (html ?: "Deze code is verlopen.").toByteArray()
            c.getOutputStream().apply {
                write(("HTTP/1.1 " + (if (html != null) "200 OK" else "410 Gone") +
                    "\r\nCache-Control: no-store\r\nReferrer-Policy: no-referrer\r\nX-Frame-Options: DENY" +
                    "\r\nContent-Type: text/html; charset=utf-8\r\nContent-Length: ${bytes.size}\r\nConnection: close\r\n\r\n").toByteArray())
                write(bytes); flush()
            }
            return
        }
        val (status, antwoord) = route(methode, pad, koppen["authorization"]?.removePrefix("Bearer ")?.trim(), body)
        val bytes = antwoord.toString().toByteArray()
        c.getOutputStream().apply {
            write("HTTP/1.1 $status ${if (status == 200) "OK" else "Error"}\r\nContent-Type: application/json; charset=utf-8\r\nContent-Length: ${bytes.size}\r\nConnection: close\r\n\r\n".toByteArray())
            write(bytes); flush()
        }
    }

    private fun lokaal(naam: String, args: Map<String,String>): JSONObject {
        if (naam in setOf("sleutel_wissen","zet_vragen","zet_merch","vraag_stellen","voorbeeld","vraag_spreken","merch_foto","youtube_like"))
            throw ActieFout("Alleen op de tv zelf")
        return Uitvoer.voer(app,naam,args)
    }

    private fun route(methode: String, pad: String, token: String?, body: String): Pair<Int, JSONObject> {
        if (methode == "GET" && pad == "/gezond") return 200 to JSONObject().put("status", "ok").put("versie", Logboek.versie(app))
        if (methode == "POST" && pad == "/koppel") {
            val gegeven = runCatching { JSONObject(body).optString("code") }.getOrDefault("")
            if (!code.wissel(gegeven)) return 401 to JSONObject().put("fout", "code")
            val t = ByteArray(24).also { random.nextBytes(it) }.joinToString("") { "%02x".format(it) }
            val inlog = Inlog(app); inlog.zetApiTokens(inlog.apiTokens() + t)
            logI("lokale api: nieuwe koppeling")
            // Tell the index too (when configured): its MCP then reaches this tv with the same token.
            app.indexAdres()?.let { adres ->
                app.achtergrond.execute {
                    runCatching { app.index.koppelApp(adres.tv, eigenIp(), t) }
                        .onSuccess { logI("lokale api aangemeld bij de index") }.onFailure { logW("aanmelden bij index: ${it.message}") }
                }
            }
            return 200 to JSONObject().put("token", t)
        }
        if (token == null || token !in Inlog(app).apiTokens()) return 401 to JSONObject().put("fout", "token")
        return when {
            methode == "GET" && pad == "/acties" -> 200 to JSONObject().put("acties", JSONArray(Catalogus.ALLE.map { a ->
                JSONObject().put("naam", a.naam).put("beschrijving", a.beschrijving).put("leest", a.leest).put("params", JSONArray(a.params.map { p ->
                    JSONObject().put("naam", p.naam).put("soort", p.soort).put("beschrijving", p.beschrijving).put("keuzes", JSONArray(p.keuzes)).put("nodig", p.nodig)
                }))
            }))
            methode == "GET" && pad == "/status" -> 200 to Uitvoer.voer(app, "status")
            // Same as /actie/<naam>, in one fixed shape: {"actie": "...", "parameters": {...}}.
            methode == "POST" && pad == "/bedien" -> {
                val o = runCatching { JSONObject(body) }.getOrElse { return 400 to JSONObject().put("fout", "json") }
                val p = o.optJSONObject("parameters") ?: JSONObject()
                val m = p.keys().asSequence().associateWith { p.get(it).toString() }
                runCatching { 200 to lokaal(o.optString("actie"), m) }.getOrElse { 400 to JSONObject().put("fout", it.message ?: "mislukt") }
            }
            methode == "POST" && pad.startsWith("/actie/") -> {
                val naam = pad.removePrefix("/actie/")
                val args = runCatching { JSONObject(body.ifEmpty { "{}" }) }.getOrElse { return 400 to JSONObject().put("fout", "json") }
                val m = args.keys().asSequence().associateWith { args.get(it).toString() }
                runCatching { 200 to lokaal(naam, m) }.getOrElse { 400 to JSONObject().put("fout", it.message ?: "mislukt") }
            }
            else -> 404 to JSONObject().put("fout", "onbekend pad")
        }
    }
}
