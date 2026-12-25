package nl.okkies.gamekings

import android.content.Context
import android.util.Log
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/** Plain settings (not secret) for this tv; every change goes through an action (see Catalogus). */
class Voorkeuren(context: Context) {
    private val p = context.applicationContext.getSharedPreferences("instellingen", Context.MODE_PRIVATE)

    var vragen: Boolean get() = p.getBoolean("vragen", false); set(v) { p.edit().putBoolean("vragen", v).apply() }
    var merch: Boolean get() = p.getBoolean("merch", false); set(v) { p.edit().putBoolean("merch", v).apply() }
    var speler: String get() = p.getString("speler", "") ?: ""; set(v) { p.edit().putString("speler", v).apply() }
    var taal: String get() = p.getString("taal","nl") ?: "nl"; set(v) { p.edit().putString("taal",v).apply() }
    var blip: Boolean get() = p.getBoolean("blip",true); set(v) { p.edit().putBoolean("blip",v).apply() }
    val rijen get() = indeling(p.getString("volgorde",null),p.getString("programmas",null))
    fun programmas(namen: List<String>) { p.edit().putString("programmas",JSONArray(namen).toString()).apply() }
    fun zichtbaar(naam:String) = if (naam=="Vault") vaultRijen else !p.getStringSet("verborgen", emptySet()).orEmpty().contains(naam)
    fun wijzig(naam:String, op:String) {
        val l = rijen.toMutableList()
        val i = l.indexOf(naam)
        val uit = p.getStringSet("verborgen", emptySet()).orEmpty().toMutableSet()
        require(i >= 0 || op=="herstel")
        when(op) {
            "herstel" -> { p.edit().remove("volgorde").remove("verborgen").remove("vault_rijen").apply(); return }
            "aan","uit" -> if (naam=="Vault") vaultRijen=op=="aan" else if(op=="aan") uit.remove(naam) else uit.add(naam)
            "omhoog","omlaag" -> java.util.Collections.swap(l,i,(i+if(op=="omhoog") -1 else 1).coerceIn(l.indices))
            else -> throw ActieFout("Ongeldige rij")
        }
        p.edit().putString("volgorde",JSONArray(l).toString()).putStringSet("verborgen",uit).apply()
    }
    var volgendeAuto: Boolean get() = p.getBoolean("volgende_auto", true); set(v) { p.edit().putBoolean("volgende_auto", v).apply() }
    var spoelstap: Int get() = p.getInt("spoelstap", 10); set(v) { p.edit().putInt("spoelstap", v).apply() }
    var sync: Boolean get() = p.getBoolean("sync", true); set(v) { p.edit().putBoolean("sync", v).apply() }
    var liveMelding: Boolean get() = p.getBoolean("live_melding", true); set(v) { p.edit().putBoolean("live_melding", v).apply() }
    /** Text size in the article screen (WebView textZoom, %). */
    var artikelZoom: Int get() = p.getInt("artikel_zoom", 130); set(v) { p.edit().putInt("artikel_zoom", v).apply() }
    var liveBron: String get() = p.getString("live_bron", "youtube") ?: "youtube"; set(v) { p.edit().putString("live_bron", v).apply() }
    var autoUpdate: Boolean get() = p.getBoolean("auto_update", true); set(v) { p.edit().putBoolean("auto_update", v).apply() }
    var icoon: String get() = p.getString("icoon", Iconen.STANDAARD) ?: Iconen.STANDAARD; set(v) { p.edit().putString("icoon", v).apply() }
    /** One-tap YouTube like after a Vault video (opt-in, never automatic); needs the Google client at the index. */
    var vaultRijen: Boolean get() = p.getBoolean("vault_rijen", true); set(v) { p.edit().putBoolean("vault_rijen", v).apply() }
    /** First-run player question answered (or chosen silently). */
    var spelerGevraagd: Boolean get() = p.getBoolean("speler_gevraagd", false); set(v) { p.edit().putBoolean("speler_gevraagd", v).apply() }
    var grapGezien: Boolean get() = p.getBoolean("grap_gezien", false); set(v) { p.edit().putBoolean("grap_gezien", v).apply() }
    var laatsteUpdateCheck: Long get() = p.getLong("update_check", 0L); set(v) { p.edit().putLong("update_check", v).apply() }
    var laatsteSync: Long get() = p.getLong("laatste_sync", 0L); set(v) { p.edit().putLong("laatste_sync", v).apply() }

    /** Current value per [Instelling.sleutel], as text (for the settings list and the API). */
    fun waarde(sleutel: String): String = when (sleutel) {
        "taal" -> taal
        "blip" -> aanUit(blip)
        "rijen" -> JSONArray(rijen.filter(::zichtbaar)).toString()
        "vragen" -> aanUit(vragen)
        "merch" -> aanUit(merch)
        "artikel_zoom" -> artikelZoom.toString()
        "speler" -> speler.ifEmpty { "youtube" }
        "volgende_auto" -> aanUit(volgendeAuto)
        "spoelstap" -> spoelstap.toString()
        "sync" -> aanUit(sync)
        "live_melding" -> aanUit(liveMelding)
        "live_bron" -> liveBron
        "auto_update" -> aanUit(autoUpdate)
        "icoon" -> icoon
        "vault_rijen" -> aanUit(vaultRijen)
        else -> ""
    }

    companion object { fun aanUit(b: Boolean) = if (b) "aan" else "uit" }
}

/** Index service address and this tv's token/name; kept with the login in EncryptedSharedPreferences. */
data class IndexAdres(val url: String, val token: String, val tv: String)

/**
 * Client for the optional index service. Every call may fail (service down, not configured):
 * callers fall back to the site itself or to the device. Call from a worker thread.
 */
class Index(private val adres: () -> IndexAdres?) {

    fun ingesteld() = adres() != null

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

    private fun open(pad: String, methode: String = "GET", body: String? = null, metToken: Boolean = true): Pair<Int, String> {
        val a = adres() ?: throw Melding("Geen index-dienst ingesteld.")
        val c = URL(a.url.trimEnd('/') + pad).openConnection() as HttpURLConnection
        try {
            c.connectTimeout = 4000; c.readTimeout = 15_000
            c.requestMethod = methode
            if (metToken) c.setRequestProperty("Authorization", "Bearer ${a.token}")
            if (body != null) {
                c.doOutput = true
                c.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                c.outputStream.use { it.write(body.toByteArray()) }
            }
            val code = c.responseCode
            val tekst = (if (code >= 400) c.errorStream else c.inputStream)?.bufferedReader()?.use { it.readText() } ?: ""
            return code to tekst
        } finally { c.disconnect() }
    }

    private fun json(pad: String, methode: String = "GET", body: String? = null, metToken: Boolean = true): JSONObject {
        val (code, tekst) = open(pad, methode, body, metToken)
        if (code != 200) throw Melding(runCatching { JSONObject(tekst).optString("fout") }.getOrNull()?.ifEmpty { null }
            ?.let { "Index: $it" } ?: "Index-dienst antwoordt niet (HTTP $code)")
        return JSONObject(tekst)
    }

    fun zoek(q: String, bron: String = "alle", pagina: Int = 1, per: Int = 24): Pagina =
        pagina(json("/zoek?q=${enc(q)}&bron=$bron&pagina=$pagina&per=$per"), per)

    fun vault(pagina: Int = 1, per: Int = 24, reeks: String? = null): Pagina =
        pagina(json("/vault?pagina=$pagina&per=$per" + (reeks?.let { "&reeks=${enc(it)}" } ?: "")), per)

    fun reeksen(): List<Pair<String, Int>> {
        val a = json("/vault/reeksen").optJSONArray("reeksen") ?: JSONArray()
        return (0 until a.length()).map { a.getJSONObject(it).let { o -> o.optString("naam") to o.optInt("aantal") } }
    }

    private fun pagina(o: JSONObject, per: Int): Pagina {
        val a = o.optJSONArray("items") ?: JSONArray()
        val totaal = o.optInt("totaal", a.length())
        return Pagina((0 until a.length()).map { item(a.getJSONObject(it)) }, ((totaal + per - 1) / per).coerceAtLeast(1))
    }

    fun kijkstand(sinds: Long): List<Stand> {
        val a = json("/kijkstand?sinds=$sinds").optJSONArray("stand") ?: JSONArray()
        return (0 until a.length()).map { Stand.van(a.getJSONObject(it)) }
    }

    fun stuur(s: Stand): Stand = Stand.van(json("/kijkstand", "POST", s.json().toString()).getJSONObject("stand"))

    fun live(): JSONObject = json("/live")
    fun reacties(postId: Long): JSONObject = json("/reacties?post=$postId")
    fun shop(): JSONObject = json("/shop")
    fun latest(): JSONObject = json("/update/latest.json", metToken = false)
    fun diag(tekst: String): JSONObject = json("/diag", "POST", JSONObject().put("tekst", tekst).toString())
    fun disqusStatus(): JSONObject = json("/disqus/status")
    fun disqusLogin(): JSONObject = json("/disqus/login")
    /** Register this tv's local API at the index, so a paired assistant can reach it through the index. */
    fun koppelApp(tv: String, ip: String, token: String): JSONObject =
        json("/koppel-app", "POST", JSONObject().put("tv", tv).put("ip", ip).put("token", token).toString())
    /** Whether the index can like on YouTube (Google client + account linked). */
    fun youtubeStatus(): JSONObject = json("/youtube/status")
    fun youtubeLoginStart(): JSONObject = json("/youtube/login/start", "POST", "{}")
    fun youtubeLoginPoll(): JSONObject = json("/youtube/login/poll", "POST", "{}")
    fun youtubeLikeStatus(video: String): JSONObject = json("/youtube/like?video=${enc(video)}")
    /** Returns (HTTP status, JSON body); 401 with fout="opnieuw_koppelen" means re-open QR sign-in. */
    fun youtubeLikeZet(video: String, like: Boolean): Pair<Int, JSONObject> {
        val (code, tekst) = open("/youtube/like", "POST", JSONObject().put("video", video).put("like", like).toString())
        val o = runCatching { JSONObject(tekst) }.getOrElse { JSONObject() }
        return code to o
    }
    fun aanbevelen(postId: Long): JSONObject = json("/disqus/aanbevelen", "POST", JSONObject().put("post", postId).toString())
    fun stem(reactie: String): JSONObject = json("/disqus/stem", "POST", JSONObject().put("reactie", reactie).put("stem", 1).toString())

    fun basis(): String? = adres()?.url?.trimEnd('/')

    companion object {
        /** An index item → the app's [Aflevering]; Vault items get a stable negative id from the video id. */
        fun item(o: JSONObject): Aflevering {
            val id = o.optString("id")
            val yt = id.removePrefix("yt:").takeIf { id.startsWith("yt:") }
            val datum = o.optString("datum").takeIf { it.length >= 10 && it != "null" }
            val ms = datum?.let { runCatching { java.time.LocalDate.parse(it.take(10)).atStartOfDay(java.time.ZoneOffset.UTC).toInstant().toEpochMilli() }.getOrNull() } ?: 0L
            return Aflevering(
                id = if (yt != null) Ontleden.vaultId(yt) else id.removePrefix("gk:").toLongOrNull() ?: 0L,
                titel = Ontleden.schoon(o.optString("titel")),
                link = o.optString("url"),
                gepubliceerdMs = ms,
                premium = o.optBoolean("premium"),
                beeld = o.optString("beeld").ifEmpty { null }?.takeIf { it != "null" },
                samenvatting = o.optString("samenvatting").takeIf { it != "null" } ?: "",
                ytId = yt,
                duurS = o.optLong("duur_s", 0L),
                reeks = o.optString("reeks").takeIf { it.isNotEmpty() && it != "null" },
            )
        }
    }
}

/** Watch progress of one item, as the index stores it (merge rule in [Ontleden.samenvoegen]). */
data class Stand(val item: String, val posMs: Long, val duurMs: Long, val af: Boolean, val tv: String, val gezetMs: Long) {
    fun json(): JSONObject = JSONObject().put("item", item).put("pos_ms", posMs).put("duur_ms", duurMs).put("af", af)
        .put("tv", tv).put("gezet_ms", gezetMs)

    companion object {
        fun van(o: JSONObject) = Stand(o.optString("item"), o.optLong("pos_ms"), o.optLong("duur_ms"), o.optBoolean("af"),
            o.optString("tv"), o.optLong("gezet_ms"))
    }
}

/** Sync of watch progress with the index, in the background; never blocks playback. */
class Sync(private val ctx: Context) {
    private val app get() = ctx.applicationContext as GamekingsApp

    private val kijk = Kijkgeheugen(ctx)
    private val v = Voorkeuren(ctx)
    private fun upload(id: Long, handmatig: Boolean): Boolean = synchronized(slot) {
        val s = kijk.teSturen(id,handmatig) ?: return false
        val tv = app.indexAdres()?.tv ?: throw ActieFout("Index ontbreekt.")
        val antwoord = app.index.stuur(s.copy(tv = tv))
        check(antwoord.item == s.item && antwoord.gezetMs >= s.gezetMs)
        kijk.neemOver(id,antwoord)
        kijk.bevestigd(id,s)
        true
    }

    fun stuur(id: Long) {
        if (!v.sync || !app.index.ingesteld() || id <= 0) return
        app.achtergrond.execute {
            if (v.sync) runCatching { upload(id,false) }.onFailure {
                Log.w(LOG,"Upload bewaard voor de volgende sync")
                // One delayed retry. The persistent flag also survives an app restart.
                android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
                    if (v.sync && kijk.teSturen(id,false) != null)
                        app.achtergrond.execute { runCatching { upload(id,false) } }
                },30000)
            }
        }
    }

    /** Manual sync is a one-off in both directions, even if periodic sync is off. */
    fun haal(handmatig: Boolean = false): Int = synchronized(slot) {
        if (!handmatig && !v.sync) return 0
        if (!app.index.ingesteld()) throw ActieFout("Geen index ingesteld.")
        val nu = System.currentTimeMillis()
        var n = 0
        var mislukt = 0
        var verzonden = 0
        val ophalen = runCatching { app.index.kijkstand(if (handmatig) 0 else v.laatsteSync) }
        ophalen.onSuccess { lijst ->
            for (s in lijst) {
                val id = s.item.removePrefix("gk:").toLongOrNull()?.takeIf { it > 0 } ?: continue
                if (kijk.neemOver(id,s)) n++
            }
            v.laatsteSync = nu - 60000
        }.onFailure { mislukt++ }
        val ids = kijk.alleStanden().sortedByDescending { it.gezetMs }.mapNotNull {
            it.item.removePrefix("gk:").toLongOrNull()?.takeIf { id -> id > 0 }
        }
        for (id in ids) {
            runCatching { if (upload(id,handmatig)) verzonden++ }.onFailure { mislukt++ }
        }
        for (id in ids.filter { kijk.zonderMetadata(it) }.take(20)) {
            runCatching { kijk.markeerGeopend(app.site.post(id)); n++ }.onFailure { mislukt++ }
        }
        if (handmatig) {
            val bericht = "$n bijgewerkt · $verzonden verstuurd"
            if (mislukt > 0) throw ActieFout("$bericht · $mislukt mislukt. Probeer opnieuw.")
            android.os.Handler(android.os.Looper.getMainLooper()).post {
                android.widget.Toast.makeText(app,bericht,android.widget.Toast.LENGTH_LONG).show()
            }
        }
        n
    }

    companion object { private val slot = Any() }
}

fun indeling(volgorde:String?, programmas:String?):List<String> {
    fun lijst(s:String?):List<String> {
        val a = JSONArray(s ?: "[]")
        return (0 until a.length()).map { a.getString(it) }
    }
    val basis = listOf("Verder kijken","Later kijken","Nieuw","Premium","Vault")+lijst(programmas)
    return (lijst(volgorde).filter { it in basis }+basis).distinct()
}
