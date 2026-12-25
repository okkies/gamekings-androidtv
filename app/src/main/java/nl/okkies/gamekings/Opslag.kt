package nl.okkies.gamekings

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.util.Log
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import org.json.JSONArray
import org.json.JSONObject

const val LOG = "Gamekings"

/** De Gamekings-login, versleuteld op het apparaat (EncryptedSharedPreferences, sleutel in de Android Keystore). */
class Inlog(context: Context) {
    private val app = context.applicationContext
    private val prefs: SharedPreferences get() = gedeeld ?: synchronized(Inlog::class.java) {
        gedeeld ?: maak().also { gedeeld = it }
    }

    private fun maak(): SharedPreferences {
        val sleutel = MasterKey.Builder(app).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build()
        @Suppress("DEPRECATION")
        return EncryptedSharedPreferences.create(
            app, BESTAND, sleutel,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
        )
    }

    // Never delete the encrypted file on an open/read error. A later read can retry.
    private fun leesVeld(naam: String, standaard: String? = null): String? = try {
        prefs.getString(naam, standaard)
    } catch (e: Exception) {
        meldFout()
        null
    }

    private fun meldFout() {
        if (gemeld.compareAndSet(false,true)) android.os.Handler(android.os.Looper.getMainLooper()).post {
            android.widget.Toast.makeText(app, "Versleutelde opslag niet beschikbaar. Probeer opnieuw. Je gegevens blijven bewaard.", android.widget.Toast.LENGTH_LONG).show()
        }
    }

    private fun schrijf(wijzig: SharedPreferences.Editor.() -> Unit) {
        try {
            check(prefs.edit().apply(wijzig).commit())
        } catch (e: Exception) {
            meldFout()
            throw ActieFout("Versleutelde opslag niet beschikbaar. Probeer opnieuw.")
        }
    }

    fun lees(): Pair<String, String>? {
        val g = leesVeld("gebruiker", null) ?: return null
        val w = leesVeld("wachtwoord", null) ?: return null
        return if (g.isNotEmpty() && w.isNotEmpty()) g to w else null
    }

    fun sleutel(dienst: String): String? = leesVeld("ai_$dienst", null)
    fun bewaar(dienst: String, waarde: String?) {
        schrijf { putString("ai_$dienst", waarde) }
        val v = Voorkeuren(app)
        if (dienst == "gemini") v.vragen = false else v.merch = false
    }
    fun actief(dienst: String): Boolean {
        val v = Voorkeuren(app)
        return (if (dienst == "gemini") v.vragen else v.merch) && !sleutel(dienst).isNullOrBlank()
    }

    fun gebruiker(): String? = leesVeld("gebruiker", null)

    fun zet(gebruiker: String, wachtwoord: String) {
        schrijf { putString("gebruiker", gebruiker).putString("wachtwoord", wachtwoord) }
    }

    /** Only the Gamekings login; the index address stays. */
    fun wis() { schrijf { remove("gebruiker").remove("wachtwoord") } }

    fun index(): IndexAdres? {
        val u = leesVeld("index_url", null) ?: return null
        val t = leesVeld("index_token", null) ?: return null
        return if (u.isNotEmpty() && t.isNotEmpty()) IndexAdres(u, t, leesVeld("tv_naam", null) ?: "tv") else null
    }

    fun zetIndex(url: String, token: String, tv: String) {
        schrijf { putString("index_url", url).putString("index_token", token).putString("tv_naam", tv) }
    }

    /** Tokens of paired AI clients (local API), as a JSON array of strings. */
    fun apiTokens(): Set<String> = runCatching {
        val a = JSONArray(leesVeld("api_tokens", "[]")); (0 until a.length()).map { a.getString(it) }.toSet()
    }.getOrDefault(emptySet())

    fun zetApiTokens(t: Set<String>) { schrijf { putString("api_tokens", JSONArray(t.toList()).toString()) } }

    companion object {
        const val BESTAND = "login"
        @Volatile private var gedeeld: SharedPreferences? = null
        private val gemeld = java.util.concurrent.atomic.AtomicBoolean()
    }
}

/**
 * Login zetten zonder iets in beeld (installatie via adb, alleen in de eigen build):
 *   am broadcast -n nl.okkies.gamekings/.LoginOntvanger --es gebruiker … --es wachtwoord …
 *   am broadcast -n nl.okkies.gamekings/.LoginOntvanger --ez wis true
 *   am broadcast -n nl.okkies.gamekings/.LoginOntvanger --es index_url http://… --es index_token … --es tv_naam tv-b
 *   am broadcast -n nl.okkies.gamekings/.LoginOntvanger --es icoon blok
 * Beschermd met android.permission.DUMP: alleen de adb-shell en het systeem mogen hem sturen, geen andere app.
 */
class LoginOntvanger : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext as GamekingsApp
        val klaar = goAsync()
        app.achtergrond.execute {
            try {
                val url = intent.getStringExtra("index_url").orEmpty()
                val token = intent.getStringExtra("index_token").orEmpty()
                val icoon = intent.getStringExtra("icoon").orEmpty()
                when {
                    icoon.isNotEmpty() -> Iconen.zet(app, icoon)
                    intent.getBooleanExtra("wis",false) -> app.wissel(null)
                    url.isNotEmpty() || token.isNotEmpty() -> {
                        require(url.isNotBlank() && token.isNotBlank())
                        Inlog(app).zetIndex(url,token,intent.getStringExtra("tv_naam").orEmpty().ifEmpty { "tv" })
                        app.verversIndex()
                    }
                    else -> app.wissel(intent.getStringExtra("gebruiker").orEmpty() to
                        intent.getStringExtra("wachtwoord").orEmpty())
                }
                klaar.resultCode = 1
            } catch (e: Exception) {
                logW("loginontvanger mislukt: ${e.javaClass.simpleName}")
                klaar.resultCode = 2
            } finally { klaar.finish() }
        }
    }
}

/** Waar hij gebleven was en wat hij al geopend heeft, per aflevering (WordPress-post-id). */
class Kijkgeheugen(context: Context) {
    private val p = context.applicationContext.getSharedPreferences("kijkgeheugen", Context.MODE_PRIVATE)

    fun positie(id: Long) = p.getLong("p_$id", 0L)
    fun duur(id: Long) = p.getLong("d_$id", 0L)
    fun geopend(id: Long) = p.getBoolean("o_$id", false)

    fun tijdstip(id: Long) = p.getLong("t_$id", 0L)
    fun af(id: Long) = p.getBoolean("a_$id", false)
    /** Which tv the position came from ("" = this one). */
    fun bronTv(id: Long) = p.getString("v_$id", "") ?: ""

    /** Local save; [sync] = also send it to the index (episodes only, see [Sync]). */
    fun bewaar(id: Long, positieMs: Long, duurMs: Long, sync: Sync? = null) {
        synchronized(p) {
            val s = Ontleden.nieuweStand(stand(id),id,positieMs,duurMs,System.currentTimeMillis()) ?: return
            p.edit().putLong("p_$id",s.posMs).putLong("d_$id",s.duurMs).putLong("t_$id",s.gezetMs)
                .putBoolean("a_$id",s.af).putString("v_$id","").putBoolean("upload_$id",id > 0).apply()
        }
        sync?.stuur(id)
    }

    fun neemOver(id: Long, daar: Stand): Boolean = synchronized(p) {
        val hier = stand(id)
        val w = Ontleden.samenvoegen(hier, daar)
        if (w == hier) return false
        val e = p.edit().putLong("p_$id",w.posMs).putLong("d_$id",w.duurMs)
            .putLong("t_$id",w.gezetMs).putBoolean("a_$id",w.af)
            .putString("v_$id",w.tv).putBoolean("o_$id",true)
        if (w.tv.isNotEmpty()) e.remove("upload_$id")
        e.apply()
        true
    }

    fun teSturen(id: Long, handmatig: Boolean): Stand? = synchronized(p) {
        stand(id)?.takeIf { id > 0 && it.tv.isEmpty() && (handmatig || p.getBoolean("upload_$id",false)) }
    }

    fun bevestigd(id: Long, verstuurd: Stand) = synchronized(p) {
        if (stand(id) == verstuurd) p.edit().remove("upload_$id").apply()
    }

    fun zonderMetadata(id: Long) = metadata(id) == null && !af(id) && Ontleden.hervatPositie(positie(id),duur(id)) > 0

    /** The local record as a [Stand] (for "verder bij … (tv)"). */
    fun stand(id: Long): Stand? = if (tijdstip(id) == 0L) null else Stand("gk:$id", positie(id), duur(id), af(id), bronTv(id), tijdstip(id))

    fun alleStanden(): List<Stand> = p.all.keys.asSequence().filter { it.startsWith("t_") }
        .mapNotNull { it.removePrefix("t_").toLongOrNull() }.mapNotNull { id ->
            stand(id)?.let { s -> if (id < 0) s.copy(item = metadata(id)?.optString("yt")?.let { "yt:$it" } ?: s.item) else s }
        }.toList()

    private fun metadata(id: Long): JSONObject? = p.getString("m_$id", null)?.let { runCatching { JSONObject(it) }.getOrNull() }

    /** Geopend, en de gegevens bewaren voor de rij Verder kijken (die moet zonder netwerk op te bouwen zijn). */
    fun markeerGeopend(a: Aflevering) = onthoud(a,true)
    fun later(id:Long) = p.contains("later_$id")
    fun bewaarLater(a:Aflevering) {
        onthoud(a,false)
        p.edit().apply {
            if(later(a.id)) remove("later_${a.id}") else putLong("later_${a.id}",System.currentTimeMillis())
        }.apply()
    }
    fun markeer(id:Long,bekeken:Boolean,sync:Sync) {
        synchronized(p) {
            val t=maxOf(System.currentTimeMillis(),tijdstip(id)+1)
            p.edit().putLong("p_$id",0L).putLong("t_$id",t).putBoolean("o_$id",true)
                .putBoolean("a_$id",bekeken).putString("v_$id","").remove("reset_$id")
                .putBoolean("upload_$id",id>0).apply()
        }
        sync.stuur(id)
    }
    private fun onthoud(a:Aflevering,geopend:Boolean) {
        val m = JSONObject().put("titel", a.titel).put("link", a.link).put("ms", a.gepubliceerdMs).put("premium", a.premium)
            .put("beeld", a.beeld ?: "").put("groot", a.beeldGroot ?: "").put("tekst", a.samenvatting)
            .put("cats", JSONArray(a.categorieen)).put("yt", a.ytId ?: "")
        p.edit().apply { if(geopend) putBoolean("o_${a.id}", true) }.putString("m_${a.id}", m.toString()).apply()
    }

    /** Begonnen en nog niet (bijna) af, laatst gekeken eerst. */
    fun verderKijken(max: Int = 20): List<Aflevering> = p.all.keys.asSequence()
        .filter { it.startsWith("m_") }
        .mapNotNull { it.removePrefix("m_").toLongOrNull() }
        .filter { Ontleden.hervatPositie(positie(it), duur(it)) > 0 && !af(it) }
        .sortedByDescending { p.getLong("t_$it", 0L) }
        .take(max).metInfo()

    fun laterKijken() = p.all.keys.asSequence().filter { it.startsWith("later_") }
        .mapNotNull { it.removePrefix("later_").toLongOrNull() }
        .sortedByDescending { p.getLong("later_$it",0L) }.metInfo()

    private fun Sequence<Long>.metInfo() = mapNotNull { id -> runCatching {
            val m = JSONObject(p.getString("m_$id", null)!!)
            val c = m.optJSONArray("cats")
            Aflevering(id, m.getString("titel"), m.getString("link"), m.optLong("ms"), m.optBoolean("premium"),
                m.optString("beeld").ifEmpty { null }, m.optString("groot").ifEmpty { null }, m.optString("tekst"),
                if (c == null) emptyList() else (0 until c.length()).map { c.optInt(it) },
                ytId = m.optString("yt").ifEmpty { null })
        }.getOrNull() }
        .toList()
}
