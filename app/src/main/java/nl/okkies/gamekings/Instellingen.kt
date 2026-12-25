package nl.okkies.gamekings

import android.app.Activity
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/** What the remote does, per screen. Only what the code really does: SpelerActivity, YtSpelerActivity, ArtikelActivity. */
val HULP = listOf(
    "Startscherm" to listOf(
        "OK" to "Aflevering openen",
        "OK vasthouden" to "Meteen afspelen",
        "↑" to "Hoofdmenu: Podcast, Vault, Zoeken, Nieuws"),
    "Tijdens een video" to listOf(
        "OK" to "Pauze en verder",
        "← →" to "Terug en vooruit spoelen",
        "↑" to "Bedieningsbalk, of de knoppen van YouTube",
        "↓ of ondertitelknop" to "Reacties lezen",
        "Terug" to "Stoppen. De app onthoudt waar je was",
        "" to "In een andere app, zoals YouTube, gelden de knoppen van die app."),
    "In een artikel" to listOf(
        "↑ ↓" to "Lezen",
        "P+ en P−" to "Tekst groter en kleiner",
        "← → en OK" to "Knoppen onderaan"),
    "Telefoon" to listOf(
        "QR-code" to "Instellingen → Account → Telefoon, of de knop Telefoon bij Zoeken",
        "" to "Je telefoon moet op hetzelfde wifi-netwerk zitten als de tv."),
)

class InstellingenActivity : Activity() {
    private val app get() = application as GamekingsApp
    private lateinit var rechts: LinearLayout
    private lateinit var links:LinearLayout
    private lateinit var inhoudScroll:ScrollView
    private val knoppen=linkedMapOf<String,TextView>()
    private var vernieuwt=false
    private var sectie="Afspelen"
    private val pad = mutableListOf<String>()
    private var focus: String? = null
    /** Sync, LIVE and the update check need the index service; without one those rows are left out. */
    private val secties by lazy { listOfNotNull("Afspelen","Vraag het Gamekings","Startscherm","Taal","Account",
        "Kijkstand en sync".takeIf { app.index.ingesteld() },"Hulp","Over deze app") }
    private val talen = listOf("nl" to "Nederlands","en" to "English","ja" to "Kengo · 日本語")
    private fun toonSectie(naam:String) {
        sectie=naam
        pad.clear()
        pad.add(naam)
        focus=null
        inhoudScroll.scrollTo(0,0)
        bouwRechts(false)
    }

    private fun markeerSectie() {
        knoppen.forEach { (naam, knop) -> knop.isSelected = naam == sectie }
    }

    fun open(naam:String) {
        if(naam in secties && links.hasFocus()) {
            if(naam!=sectie) toonSectie(naam)
            naarInhoud()
        } else if(pad.size<4) {
            pad+=naam
            inhoudScroll.scrollTo(0,0)
            bouwRechts(true)
        }
    }
    private fun naarInhoud() {
        val doel=(0 until rechts.childCount).map { rechts.getChildAt(it) }.filter { it.hasFocusable() }
        (doel.firstOrNull { it.tag==focus } ?: doel.firstOrNull())?.requestFocus()
        focus=null
        markeerSectie()
    }
    override fun onBackPressed() {
        when {
            links.hasFocus() -> finish()
            pad.size>1 -> {
                focus=pad.removeAt(pad.lastIndex)
                bouwRechts(true)
            }
            else -> knoppen[sectie]?.requestFocus()
        }
    }

    override fun dispatchKeyEvent(e:android.view.KeyEvent):Boolean {
        if(e.action==android.view.KeyEvent.ACTION_DOWN) {
            when {
                links.hasFocus() && e.keyCode==android.view.KeyEvent.KEYCODE_DPAD_RIGHT -> {
                    if(e.repeatCount==0) naarInhoud()
                    return true
                }
                rechts.hasFocus() && e.keyCode==android.view.KeyEvent.KEYCODE_DPAD_LEFT -> {
                    val buur=currentFocus?.focusSearch(View.FOCUS_LEFT)
                    if(buur==null || !binnen(buur,rechts)) {
                        if(e.repeatCount==0) onBackPressed()
                        return true
                    }
                }
            }
        }
        return super.dispatchKeyEvent(e)
    }

    private fun binnen(v:View,groep:ViewGroup):Boolean {
        var p=v.parent
        while(p!=null) { if(p===groep) return true; p=p.parent }
        return false
    }

    private fun menu(titel:String,sub:String="") =
        rij(titel,sub,actieKnop("Openen","menu_openen",{mapOf("menu" to titel)}))
    /** A list of choices: the current one ticked, no › (that marks a submenu), OK chooses and goes back. */
    private fun opties(actie:String, veld:String, nu:String, keuzes:List<Pair<String,String>>, na:()->Unit = {}) {
        keuzes.forEach { (waarde,naam) ->
            val t = (if(waarde==nu) "✓  " else "")+naam
            val r = actieRij(t,"",actieKnop(naam,actie,{ mapOf(veld to waarde) }) { na(); onBackPressed() },submenu=false)
            rechts.addView(r, LinearLayout.LayoutParams(-1,-2))
            if(waarde==nu) focus=t
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setBackgroundColor(Kleur.ACHTERGROND)
            setPadding(dp(48),dp(34),dp(80),dp(24))
        }
        sectie=intent.getStringExtra("sectie")?.takeIf { it in secties } ?: secties.first()
        pad.add(sectie)
        links=LinearLayout(this).apply {
            orientation=LinearLayout.VERTICAL
            setPadding(0,0,dp(20),0)
            addView(woordmerk(),LinearLayout.LayoutParams(-2,dp(23)))
            addView(kop("Instellingen",24f).apply { setPadding(0,dp(14),0,dp(16)) })
        }
        for(naam in secties) {
            val knop=actieKnop(naam,"menu_openen",{mapOf("menu" to naam)}).apply {
                gravity=Gravity.START or Gravity.CENTER_VERTICAL
                setPadding(dp(13),dp(5),dp(10),dp(9))
                minHeight=dp(43)
                setOnFocusChangeListener { _,actief ->
                    if(actief && !vernieuwt && (naam!=sectie || pad.size>1)) toonSectie(naam)
                    markeerSectie()
                }
            }
            knoppen[naam]=knop
            links.addView(knop,LinearLayout.LayoutParams(-1,-2).apply { bottomMargin=dp(3) })
        }
        root.addView(ScrollView(this).apply {
            isVerticalScrollBarEnabled=false
            isFocusable=false
            addView(links)
        },LinearLayout.LayoutParams(dp(248),-1))
        rechts = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(10),dp(10),dp(10),dp(32))
        }
        inhoudScroll=ScrollView(this).apply {
            isFocusable=false
            isVerticalScrollBarEnabled = false
            background = vlak(0xff171717.toInt())
            addView(rechts)
        }
        root.addView(inhoudScroll,LinearLayout.LayoutParams(0,-1,1f))
        setContentView(root)
        knoppen.getValue(sectie).requestFocus()
        if(intent.hasExtra("sectie")) bouwRechts(true)
    }

    private fun rij(titel: String, uitleg: String, actie: TextView? = null, aan: Boolean? = null) {
        rechts.addView(actieRij(titel, uitleg, actie, aan), LinearLayout.LayoutParams(-1,-2))
    }

    private fun herlaad(): (org.json.JSONObject) -> Unit = {
        bouwRechts()
        Updater.misschien(app) { bouwRechts() }
    }

    private fun bouwRechts(naarRechts:Boolean = !links.hasFocus()) {
        if (isDestroyed || isFinishing) return
        val oud = rechts.focusedChild?.tag
        vernieuwt=true
        rechts.removeAllViews()
        val v = Voorkeuren(this)
        val s=pad.lastOrNull() ?: sectie
        rechts.addView(kop(s,18f,Kleur.GOUD).apply { setPadding(dp(18),dp(10),0,dp(8)) })
        inhoud(s,v)
        vernieuwt=false
        markeerSectie()
        if(!naarRechts) return
        val doel = (0 until rechts.childCount).map { rechts.getChildAt(it) }.firstOrNull { it.tag==focus && it.hasFocusable() }
        focus = null
        val rijen = (0 until rechts.childCount).map { rechts.getChildAt(it) }.filter { it.hasFocusable() }
        (doel ?: rijen.firstOrNull { it.tag == oud } ?: rijen.firstOrNull())?.requestFocus()
    }

    private fun inhoud(sectie: String, v: Voorkeuren) {
        when (sectie) {
            "Taal" -> opties("zet_taal","taal",v.taal,talen)
            "Spoelstap links/rechts" -> opties("zet_spoelstap","seconden",v.spoelstap.toString(),Catalogus.SPOELSTAPPEN.map { it to "$it s" })
            Spelers.TITEL -> {
                opties("zet_speler","speler",v.speler.ifBlank { if (BuildConfig.EIGEN_BUILD) "youtube" else "" },Spelers.keuzes(this)) { Spelers.gekozen(this) }
                rechts.addView(tekst(Spelers.ZELF_KIEZEN, 13f).apply { setPadding(dp(18),dp(14),dp(18),0) })
                rechts.addView(tekst(Spelers.RECLAME, 13f).apply { setPadding(dp(18),dp(6),dp(18),0) })
            }
            "Live kijken via" -> opties("zet_live_bron","bron",v.liveBron,listOf("youtube" to "YouTube","twitch" to "Twitch"))
            "Tekstgrootte nieuws" -> opties("zet_artikel_zoom","procent",v.artikelZoom.toString(),(80..220 step 10).map { "$it" to "$it %" })
            "Rijen" -> {
                rij("Terug naar standaard","",actieKnop("Herstel","zet_rijen",{ mapOf("rij" to "*","bewerking" to "herstel") },klaar=herlaad()))
                v.rijen.forEachIndexed { i, naam -> menu(naam,"${i+1}  ·  "+if(v.zichtbaar(naam)) "Aan" else "Uit") }
            }
            "Vraag het Gamekings","Uber nerd" -> {
                val kluis = Inlog(this)
                fun dienst(id: String, titel: String, aan: Boolean, actie: String) {
                    val gezet = kluis.sleutel(id) != null
                    rij(titel, if (gezet) "Sleutel wissen en uitschakelen" else "Scan de QR-code met je telefoon",
                        actieKnop("Sleutel", "sleutel_openen", { mapOf("dienst" to id) }))
                    if (gezet) schakelaar(if (id == "gemini") "Vragen toestaan" else "Merchfoto’s toestaan",
                        "Alleen op jouw verzoek", actie, aan)
                }
                if(sectie=="Uber nerd") {
                    rechts.addView(tekst("Maak een gekke merchfoto met je eigen gratis Cloudflare-account. Alleen als je zelf een foto vraagt, sturen we het plaatje naar Cloudflare."))
                    dienst("merch","Merch · Cloudflare Free",v.merch,"zet_merch")
                    return
                }
                schakelaar("Riff-geluid","Tikgeluid bij tekst","zet_blip",v.blip)
                dienst("gemini","Gemini",v.vragen,"zet_vragen")
                if (kluis.actief("gemini")) rij("Vraag het Gamekings","Typ of spreek je vraag in",actieKnop("Vraag", "vraag_openen"))
            }
            "Account" -> {
                val wie = Inlog(this).gebruiker()
                rij("Gamekings-account", wie?.let { "Ingelogd als $it" } ?: "Nog niet ingelogd",
                    actieKnop(if (wie == null) "Inloggen" else "Wijzigen", "inloggen_openen"))
                if (wie != null) rij("Uitloggen", "Wist de login op deze tv", actieKnop("Uitloggen", "uitloggen", klaar = herlaad()))
                rij("Nog geen Premium?", "QR naar gamekings.tv/get-premium", actieKnop("Toon QR", "geen_account"))
                rij("Telefoon","Koppelen en bedienen",actieKnop("Koppelen","telefoon",{mapOf("plek" to "instellingen")}))
                rij("Steun Gamekings", "Premium en merch via QR", actieKnop("Openen", "steun_openen"))
            }
            "Afspelen" -> {
                menu(Spelers.TITEL,Spelers.naam(this,v.speler))
                schakelaar("Volgende aflevering", "Start na 10 s aftellen; terug = stoppen", "zet_volgende_auto", v.volgendeAuto)
                menu("Spoelstap links/rechts","${v.spoelstap} s")
            }
            "Startscherm" -> {
                menu("Rijen","Kies wat je ziet en in welke volgorde")
                if(app.index.ingesteld()) {
                    schakelaar("LIVE-banner","Bovenaan als Gamekings live is","zet_live_melding",v.liveMelding)
                    menu("Live kijken via",if(v.liveBron=="youtube") "YouTube" else "Twitch")
                }
                menu("Tekstgrootte nieuws","${v.artikelZoom} %")
                rij("Nieuwslezer", "De nieuwskoppen in tekstballonnen", actieKnop("Openen", "nieuwslezer_openen"))
            }
            "Updates" -> {
                // Everything about updates in one place, with the same words as the update notice.
                rij("Huidige versie", BuildConfig.VERSION_NAME)
                rij(Updater.staat(app), Updater.gezocht(app))
                rechts.addView(LinearLayout(this).apply {
                    setPadding(dp(18),dp(6),dp(18),dp(10))
                    if (Updater.beschikbaar(app)) addView(actieKnop("Nu updaten","update_installeren"),
                        LinearLayout.LayoutParams(-2,-2).apply { marginEnd = dp(12) })
                    addView(actieKnop("Zoeken naar updates","update_controleren",klaar=herlaad()))
                    tag = "updateknoppen"
                }, LinearLayout.LayoutParams(-1,-2))
                schakelaar("Automatisch bijwerken", "Zoekt één keer per dag, als je de app opent", "zet_auto_update", v.autoUpdate)
            }
            "Kijkstand en sync" -> {
                schakelaar("Kijkstand op alle tv's", "De laatste wijziging telt, ook bij Niet bekeken", "zet_sync", v.sync)
                val adres = app.indexAdres()
                rij("Nu synchroniseren", adres?.let { "Deze tv heet \"${it.tv}\"" } ?: "Niet ingesteld (zie README)",
                    actieKnop("Nu syncen", "kijkstand_nu_syncen", klaar = herlaad()))
            }
            // One block that takes the focus, so → and ↓ can scroll it when the TV uses a larger font.
            "Hulp" -> rechts.addView(LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                isFocusable = true
                HULP.forEach { (groep, regels) ->
                addView(kop(groep, 15f).apply { setPadding(dp(18), dp(5), 0, dp(1)) })
                regels.forEach { (toets, wat) ->
                    addView(LinearLayout(context).apply {
                        setPadding(dp(18), dp(1), dp(18), dp(1))
                        if (toets.isNotEmpty()) addView(tekst(toets, 14f, Kleur.TEKST), LinearLayout.LayoutParams(dp(170), -2))
                        addView(tekst(wat, 14f), LinearLayout.LayoutParams(0, -2, 1f))
                    }, LinearLayout.LayoutParams(-1, -2))
                }
                }
            }, LinearLayout.LayoutParams(-1, -2))
            "Over deze app" -> {
                menu("Uber nerd","Gekke merchfoto")
                if (app.index.ingesteld()) menu("Updates", Updater.staat(app)) else rij("Huidige versie", BuildConfig.VERSION_NAME)
                rij("App-icoon", Iconen.naam(v.icoon), actieKnop("Kies", "icoon_kiezen"))
                rij("Diagnose", "Logboek, versie, tv en netwerk; geheimen gemaskeerd", actieKnop("Delen via QR", "diagnose_delen"))
                rij("Diagnose bewaren", "Als bestand op de tv", actieKnop("Bewaren", "diagnose_bewaren"))
                val gekoppeld = Inlog(this).apiTokens().isNotEmpty()
                rij("Assistent koppelen", if (gekoppeld) "Aan: je AI-assistent kan de app bedienen" else "Uit",
                    if (gekoppeld) actieKnop("Ontkoppelen", "ai_ontkoppelen", klaar = herlaad()) else actieKnop("Koppelcode", "ai_koppelcode"))
                rechts.addView(kop("Onofficiële fan-app", 15f).apply { setPadding(0, dp(14), 0, dp(4)) })
                rechts.addView(tekst("Gemaakt door een kijker, niet door of namens Gamekings. Naam en logo zijn van Gamekings.\n$DISCLAIMER\n\nBroncode en licentie: zie de README van het project.", 13f))
                rechts.addView(tekst(GRAP_NL, 13f).apply { setPadding(0, dp(14), 0, 0) })
                rij("Disclaimer", "Het scherm van de eerste keer nog eens", actieKnop("Toon", "grap_tonen"))
            }
            else -> if(sectie in v.rijen) {
                val aan=v.zichtbaar(sectie)
                fun knop(label:String,op:String) = actieKnop(label,"zet_rijen",{ mapOf("rij" to sectie,"bewerking" to op) },klaar=herlaad())
                rij("Tonen","Positie ${v.rijen.indexOf(sectie)+1}",knop("Tonen",if(aan) "uit" else "aan"),aan)
                if(sectie!=v.rijen.first()) rij("Omhoog","",knop("Omhoog","omhoog"))
                if(sectie!=v.rijen.last()) rij("Omlaag","",knop("Omlaag","omlaag"))
            }
        }
    }

    private fun schakelaar(titel: String, uitleg: String, actie: String, aan: Boolean) =
        rij(titel, uitleg, actieKnop(if (aan) "Aan" else "Uit", actie, { mapOf("aan" to if (aan) "uit" else "aan") }, klaar = herlaad()), aan)

    override fun onResume() {
        super.onResume()
        bouwRechts()
        Updater.misschien(app) { bouwRechts() }
    }
}
