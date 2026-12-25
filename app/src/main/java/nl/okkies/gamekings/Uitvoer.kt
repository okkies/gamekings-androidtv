package nl.okkies.gamekings

import android.app.Activity
import android.content.Intent
import android.os.Handler
import android.os.Looper
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** What a playing screen offers to the actions (SpelerActivity, YtSpelerActivity). */
interface Bedienbaar {
    fun status(): JSONObject
    fun pauze()
    fun verder()
    fun wissel()
    fun stop()
    fun spoel(ms: Long)
    fun gaNaar(ms: Long)
}

/** An action that could not be done, with a sentence for the screen or the API caller. */
class ActieFout(zin: String) : Exception(zin)

/**
 * Executes the actions of [Catalogus]. Buttons call [async]; the local API calls [voer] from its own thread.
 * Screen work is posted to the main thread and awaited, network work runs on the calling thread.
 */
object Uitvoer {
    private val hoofd = Handler(Looper.getMainLooper())
    /** The screen that plays right now, if any. */
    @Volatile var speler: Bedienbaar? = null
    /** Current pixel news reader, if open. */
    @Volatile var nieuws: NieuwsActivity? = null
    @Volatile var artikel: ArtikelActivity? = null

    /** From a button: run [naam] off the main thread, then [klaar] on the main thread (errors become a toast). */
    fun async(app: GamekingsApp, naam: String, args: Map<String, String> = emptyMap(), rij: List<Aflevering> = emptyList(), klaar: (JSONObject) -> Unit = {}) {
        app.achtergrond.execute {
            val r = runCatching { voer(app, naam, args, rij) }
            hoofd.post {
                r.onSuccess(klaar).onFailure { e ->
                    logW("actie $naam mislukt: ${e.message}")
                    app.activiteit()?.let { android.widget.Toast.makeText(it, vertaal(Voorkeuren(it).taal,e.message ?: "Mislukt"), android.widget.Toast.LENGTH_LONG).show() }
                }
            }
        }
    }

    private fun <T> opHoofd(f: () -> T): T {
        if (Looper.myLooper() == Looper.getMainLooper()) return f()
        var uit: Result<T>? = null
        val klaar = CountDownLatch(1)
        hoofd.post { uit = runCatching(f); klaar.countDown() }
        if (!klaar.await(10, TimeUnit.SECONDS)) throw ActieFout("Het scherm reageert niet.")
        return uit!!.getOrThrow()
    }

    private fun scherm(app: GamekingsApp): Activity = app.activiteit() ?: throw ActieFout("De app staat niet open op de tv.")

    private fun start(app: GamekingsApp, i: Intent) = opHoofd {
        val a = app.activiteit()
        if (a != null) a.startActivity(i) else app.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    private fun qrAdres(url: String): String = url.takeIf { Ontleden.geldigeLink(it) }
        ?: throw ActieFout("Geen bruikbare QR-link ontvangen. Probeer opnieuw.")

    private fun ok(extra: JSONObject = JSONObject()) = extra.put("ok", true)
    private fun aan(args: Map<String, String>) = when (args["aan"]?.lowercase()) {
        "aan", "true", "1", "ja", "on" -> true
        "uit", "false", "0", "nee", "off" -> false
        else -> throw ActieFout("aan moet aan of uit zijn")
    }
    private fun nodig(args: Map<String, String>, k: String) = args[k]?.takeIf { it.isNotBlank() } ?: throw ActieFout("parameter $k ontbreekt")

    fun items(l: List<Aflevering>): JSONArray = JSONArray(l.map { a ->
        JSONObject().put("item", a.sleutel).put("titel", a.titel).put("premium", a.premium).put("url", a.link)
            .put("datum", a.gepubliceerdMs).put("reeks", a.reeks ?: JSONObject.NULL)
    })

    /** Turns an item key into something playable; for gk: without metadata the site is asked. */
    fun aflevering(app: GamekingsApp, sleutel: String, titel: String?): Aflevering = when {
        sleutel.startsWith("yt:") -> sleutel.removePrefix("yt:").let { yt ->
            Aflevering(Ontleden.vaultId(yt), titel ?: "YouTube-video", "https://www.youtube.com/watch?v=$yt", 0L, false, "https://i.ytimg.com/vi/$yt/hqdefault.jpg", ytId = yt)
        }
        sleutel.startsWith("gk:") -> app.site.post(sleutel.removePrefix("gk:").toLongOrNull() ?: throw ActieFout("onbekend item $sleutel"))
        else -> throw ActieFout("item moet gk:<id> of yt:<id> zijn")
    }

    fun voer(app: GamekingsApp, naam: String, args: Map<String, String> = emptyMap(), rij: List<Aflevering> = emptyList()): JSONObject {
        if (naam !in Catalogus.NAMEN) throw ActieFout("onbekende actie $naam")
        logI("actie $naam ${args.keys.joinToString(",")}")
        val v = Voorkeuren(app)
        return when (naam) {
            "sleutel_openen" -> {
                val d = nodig(args,"dienst")
                if (d !in listOf("gemini","merch")) throw ActieFout("Onbekende dienst")
                start(app, Intent(app,SleutelActivity::class.java).putExtra("dienst",d)); ok()
            }
            "sleutel_wissen" -> { opHoofd { (scherm(app) as SleutelActivity).wis() }; ok() }
            "zet_vragen" -> { v.vragen = aan(args) && Inlog(app).sleutel("gemini") != null; ok() }
            "zet_merch" -> { v.merch = aan(args) && Inlog(app).sleutel("merch") != null; ok() }
            "reactie_telefoon" -> {
                opHoofd { when(val a=scherm(app)) {
                    is SpelerActivity -> a.koppel()
                    is YtSpelerActivity -> a.koppel()
                    else -> throw ActieFout("Er speelt niets.")
                } }
                ok()
            }
            "voorbeeld" -> { opHoofd { (scherm(app) as VraagActivity).voorbeeld(nodig(args,"q")) }; ok() }
            "vraag_openen" -> { start(app,Intent(app,VraagActivity::class.java)); ok() }
            "vraag_stellen" -> { opHoofd { (scherm(app) as VraagActivity).vraag() }; ok() }
            "vraag_spreken" -> { opHoofd { (scherm(app) as VraagActivity).spreek() }; ok() }
            "ongedaan" -> {
                opHoofd {
                    val a = scherm(app)
                    if (a is VraagActivity) a.herstel()
                    else if (a.intent.getBooleanExtra("uitVraag",false)) a.finish()
                }
                ok()
            }
            "merch_foto" -> { opHoofd { (scherm(app) as SteunActivity).maakFoto() }; ok() }
            // ── reading
            "status" -> opHoofd { speler?.status() } ?: JSONObject().put("speelt", false)
            "zoek_resultaten" -> {
                val q = nodig(args, "q")
                val p = if (args["bron"]!="site" && app.index.ingesteld()) app.index.zoek(q, args["bron"] ?: "alle") else app.site.afleveringen(Site.CAT_VIDEOS, 1, q)
                JSONObject().put("items", items(p.items))
            }
            "vault_lijst" -> JSONObject().put("items", items(if(app.index.ingesteld()) app.index.vault(reeks = args["reeks"]).items else app.site.gamekings()))
            "kijkstand" -> JSONObject().put("stand", JSONArray(Kijkgeheugen(app).alleStanden().map { it.json() }))
            "live_status" -> app.index.live()
            "instellingen_lijst" -> JSONObject().put("instellingen", JSONArray(InstellingenTabel.RIJEN.map {
                JSONObject().put("titel", it.titel).put("actie", it.actie).put("waarde", v.waarde(it.sleutel))
            }))

            // ── navigation
            "open_scherm" -> {
                val doel = when (nodig(args, "scherm")) {
                    "start" -> Intent(app, HoofdActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP)
                    "podcast" -> Intent(app,PodcastActivity::class.java)
                    "vault" -> Intent(app, VaultActivity::class.java)
                    "zoeken" -> Intent(app, LijstActivity::class.java).putExtra("zoeken", true)
                    "instellingen" -> Intent(app, InstellingenActivity::class.java)
                    "steun" -> Intent(app, SteunActivity::class.java)
                    "account" -> Intent(app, InstellingenActivity::class.java).putExtra("sectie", "Account")
                    "nieuws" -> Intent(app, NieuwsActivity::class.java)
                    else -> throw ActieFout("onbekend scherm")
                }
                start(app, doel); ok()
            }
            "zoek" -> { start(app, Intent(app, LijstActivity::class.java).putExtra("zoeken", true).putExtra("q", nodig(args, "q")).putExtra("uitVraag",app.activiteit() is VraagActivity)); ok() }
            "open_alles" -> {
                val c = nodig(args, "categorie").toIntOrNull() ?: throw ActieFout("categorie moet een getal zijn")
                start(app, Intent(app, LijstActivity::class.java).putExtra("categorie", c).putExtra("titel", args["titel"] ?: "Alle video's")); ok()
            }
            "open_reeks" -> { if (!app.index.ingesteld()) throw ActieFout("Geen index ingesteld."); start(app, Intent(app, LijstActivity::class.java).putExtra("reeks", nodig(args, "reeks"))); ok() }
            "terug" -> { opHoofd { @Suppress("DEPRECATION") scherm(app).onBackPressed() }; ok() }

            // ── playback
            "aflevering_keuze" -> { opHoofd { (scherm(app) as AfleveringPagina).kies(nodig(args,"keuze")) }; ok() }
            "maker_tonen" -> { opHoofd { (scherm(app) as SteunActivity).toonMaker(nodig(args,"nr").toInt()) }; ok() }
            "sponsor_tonen" -> { opHoofd { (scherm(app) as AfleveringPagina).sponsor() }; ok() }
            "speel" -> {
                val a = aflevering(app, nodig(args, "item"), args["titel"])
                opHoofd { val s = app.activiteit(); if (s != null) s.speel(a,Kijkgeheugen(app),if(s is AfleveringPagina) s.intent.wachtrij() else rij,args["start"]?.toLongOrNull()?.coerceIn(0,86400)) else app.speelZonderScherm(a) }
                ok(JSONObject().put("titel", a.titel))
            }
            "pauze" -> { opHoofd { (speler ?: throw ActieFout("Er speelt niets.")).pauze() }; ok() }
            "verder" -> { opHoofd { (speler ?: throw ActieFout("Er speelt niets.")).verder() }; ok() }
            "speel_pauze" -> { opHoofd { (speler ?: throw ActieFout("Er speelt niets.")).wissel() }; ok() }
            "stop" -> { opHoofd { (speler ?: throw ActieFout("Er speelt niets.")).stop() }; ok() }
            "spoel" -> { val ms = nodig(args, "ms").toLong(); opHoofd { (speler ?: throw ActieFout("Er speelt niets.")).spoel(ms) }; ok() }
            "ga_naar" -> { val ms = nodig(args, "ms").toLong(); opHoofd { (speler ?: throw ActieFout("Er speelt niets.")).gaNaar(ms) }; ok() }
            "volgende" -> {
                opHoofd {
                    val scherm = scherm(app)
                    if ((scherm !is NaAfleveringActivity && scherm !is SpelerActivity) || !scherm.hasWindowFocus())
                        throw ActieFout("Geen zichtbare afspeelsessie.")
                    val rest = scherm.intent.wachtrij()
                    val a = rest.firstOrNull() ?: throw ActieFout("Er staat geen volgende aflevering klaar.")
                    scherm.speel(a,Kijkgeheugen(app),rest.drop(1))
                    scherm.intent.removeExtra("wachtrij")
                    ok(JSONObject().put("titel",a.titel))
                }
            }
            "live_kijken" -> {
                val l = app.index.live()
                if (!l.optBoolean("live")) throw ActieFout("Gamekings is nu niet live.")
                if (v.liveBron == "twitch") opHoofd { Spelers.openUrl(scherm(app), l.optString("twitch", "https://www.twitch.tv/gamekings")) }
                else {
                    val yt = l.optJSONObject("youtube")?.optString("id")?.ifEmpty { null } ?: throw ActieFout("Geen YouTube-stream gevonden.")
                    opHoofd { Spelers.open(scherm(app), yt, l.optJSONObject("youtube")?.optString("titel") ?: "Live", 0L) }
                }
                ok()
            }

            // ── after an episode, comments
            "reacties_tonen" -> {
                val a = aflevering(app, nodig(args, "item"), args["titel"])
                start(app, Intent(app, NaAfleveringActivity::class.java).putExtra("item", a.sleutel).putExtra("titel", a.titel).putExtra("link", a.link))
                ok()
            }
            "telefoon" -> {
                val plek=nodig(args,"plek")
                require(plek in setOf("reacties","account","zoeken","vraag","instellingen","koppelingen","diagnose"))
                val i=Intent(app,SleutelActivity::class.java).putExtra("dienst",plek)
                opHoofd {
                    val bron=app.activiteit()?.intent
                    i.putExtra("link",bron?.getStringExtra("link")).putExtra("item",bron?.getStringExtra("item"))
                }
                start(app,i); ok()
            }
            "aanbevelen" -> { throw ActieFout("Stem op je telefoon via de reactiepagina.") }
            "reactie_omhoog" -> { throw ActieFout("Stem op je telefoon via de reactiepagina.") }
            "disqus_koppelen" -> { start(app,Intent(app,SleutelActivity::class.java).putExtra("dienst","reacties")); ok() }

            // ── account and support
            "inloggen_openen" -> {
                val i = Intent(app, InlogActivity::class.java)
                args["item"]?.takeIf { it.isNotBlank() }?.let { i.putAflevering(aflevering(app, it, args["titel"])) }
                opHoofd { (app.activiteit() as? GeenAccountActivity)?.let { i.metRij(it.intent.wachtrij()) } }
                start(app, i); ok()
            }
            "inloggen" -> {
                app.wissel(nodig(args,"gebruiker") to nodig(args,"wachtwoord"))
                args["item"]?.takeIf { it.isNotBlank() }?.let { k ->
                    val a = aflevering(app, k, args["titel"])
                    val rest = opHoofd { (app.activiteit() as? InlogActivity)?.intent?.wachtrij().orEmpty() }
                    start(app, Intent(app, SpelerActivity::class.java).putAflevering(a).metRij(rest))
                }
                ok()
            }
            "uitloggen" -> { app.wissel(null); ok() }
            "geen_account" -> { start(app, Intent(app, GeenAccountActivity::class.java)); ok() }
            "steun_openen" -> { start(app, Intent(app, SteunActivity::class.java)); ok() }
            "nieuwslezer_openen" -> { start(app, Intent(app, NieuwsActivity::class.java)); ok() }
            "nieuws_volgende" -> { opHoofd { (nieuws ?: throw ActieFout("De nieuwslezer is niet open.")).stap(1) }; ok() }
            "nieuws_vorige" -> { opHoofd { (nieuws ?: throw ActieFout("De nieuwslezer is niet open.")).stap(-1) }; ok() }
            "nieuws_lezen" -> { opHoofd { (nieuws ?: throw ActieFout("De nieuwslezer is niet open.")).lees() }; ok() }
            "artikel_video" -> { opHoofd { (artikel ?: throw ActieFout("Er is geen artikel open.")).video(args["yt"].orEmpty()) }; ok() }
            "artikel_links" -> { opHoofd { (artikel ?: throw ActieFout("Geen artikel open.")).toonLinks() }; ok() }
            "artikel_qr" -> { opHoofd { (artikel ?: throw ActieFout("Er is geen artikel open.")).qr() }; ok() }

            // ── settings
            "menu_openen" -> { opHoofd { (scherm(app) as InstellingenActivity).open(nodig(args,"menu")) }; ok() }
            "zet_taal" -> { v.taal = nodig(args,"taal").also { require(it in listOf("nl","en","ja")) }; ok() }
            "zet_blip" -> { v.blip = aan(args); ok() }
            "zet_rijen" -> { v.wijzig(nodig(args,"rij"),nodig(args,"bewerking")); ok() }
            "zet_speler" -> {
                val s = nodig(args, "speler")
                val geldig = s in Catalogus.SPELERS_VAST || Spelers.opties(app).any { it.pakket == s }
                if (!geldig) throw ActieFout("speler $s staat niet op deze tv")
                v.speler = s; v.spelerGevraagd = true; Spelers.gekozen(app); ok()
            }
            "grap_tonen" -> { start(app, Intent(app, GrapActivity::class.java)); ok() }
            "grap_gezien" -> { v.grapGezien = true; opHoofd { (app.activiteit() as? GrapActivity)?.finish() }; ok() }
            "speler_kiezen" -> { start(app, Intent(app, SpelerKeuzeActivity::class.java)); ok() }
            "icoon_kiezen" -> { start(app, Intent(app, IcoonKeuzeActivity::class.java)); ok() }
            "zet_volgende_auto" -> { v.volgendeAuto = aan(args); ok() }
            "zet_artikel_zoom" -> {
                val n = nodig(args, "procent").toIntOrNull()?.takeIf { it in 80..220 } ?: throw ActieFout("kies 80 tot 220")
                v.artikelZoom = n; ok()
            }
            "zet_spoelstap" -> {
                val s = nodig(args, "seconden"); if (s !in Catalogus.SPOELSTAPPEN) throw ActieFout("kies 10, 15 of 30")
                v.spoelstap = s.toInt(); ok()
            }
            "zet_sync" -> { v.sync = aan(args); ok() }
            "zet_live_melding" -> { v.liveMelding = aan(args); ok() }
            "zet_live_bron" -> {
                val b = nodig(args, "bron"); if (b !in listOf("youtube", "twitch")) throw ActieFout("kies youtube of twitch")
                v.liveBron = b; ok()
            }
            "zet_auto_update" -> { v.autoUpdate = aan(args); ok() }
            "zet_icoon" -> { opHoofd { Iconen.zet(app, nodig(args, "icoon")) }; ok() }
            "zet_vault_rijen" -> { v.vaultRijen = aan(args); ok() }
            "youtube_extern" -> {
                opHoofd { (scherm(app) as? YtSpelerActivity ?: throw ActieFout("Geen YouTube-video open.")).extern() }
                ok()
            }
            "youtube_like" -> {
                if (!BuildConfig.EIGEN_BUILD) throw ActieFout("Niet beschikbaar in deze build.")
                opHoofd { (scherm(app) as? AfleveringPagina ?: throw ActieFout("Geen video open.")).toggleYoutubeLike() }
                ok()
            }
            "youtube_login_opnieuw" -> {
                if (!BuildConfig.EIGEN_BUILD) throw ActieFout("Niet beschikbaar in deze build.")
                opHoofd { (scherm(app) as? YoutubeLoginActivity ?: throw ActieFout("Geen YouTube-login open.")).startCode() }
                ok()
            }

            // ── maintenance
            "update_controleren" -> {
                val u = Updater.controleer(app)
                if (u != null && app.activiteit() !is InstellingenActivity) start(app, Updater.paneel(app, u))
                JSONObject().put("ok", true).put("nieuw", u != null).put("versie", u?.optString("versionName") ?: Logboek.versie(app))
            }
            "update_installeren" -> { Updater.installeer(app); ok() }
            "diagnose_delen" -> { start(app,Intent(app,SleutelActivity::class.java).putExtra("dienst","diagnose")); ok() }
            "diagnose_bewaren" -> {
                val f = Diagnose.bewaar(app)
                start(app, Paneel.intent(app, "Diagnose bewaard", listOf("Op de tv bewaard als:", f.absolutePath), null))
                ok(JSONObject().put("pad", f.absolutePath))
            }
            "kijkstand_nu_syncen" -> {
                val n = Sync(app).haal(handmatig = true)
                ok(JSONObject().put("overgenomen",n))
            }
            "ai_koppelcode" -> {
                val code = opHoofd { app.startApi().nieuweCode() }
                start(app, Paneel.intent(app, "Koppelen met je AI-assistent", listOf(
                    "Koppelcode: $code", "Geldig 10 minuten. De app luistert alleen op je thuisnetwerk (poort ${LokaleApi.POORT}).",
                    "Ontkoppelen kan bij Instellingen → Over deze app."), null, groot = code))
                ok()
            }
            "ai_ontkoppelen" -> { Inlog(app).zetApiTokens(emptySet()); opHoofd { app.stopApi() }; ok() }
            else -> throw ActieFout("actie $naam is niet geïmplementeerd")
        }
    }
}

/** Play without a screen in front (API call while the app is in the background): start the app on the item. */
fun GamekingsApp.speelZonderScherm(a: Aflevering) {
    startActivity(Intent(this, HoofdActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        .putExtra("speel", a.sleutel).putExtra("titel", a.titel))
}
