package nl.okkies.gamekings

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Rect
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.TextUtils
import android.util.Log
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.concurrent.Executors

/**
 * Open an item (the body of action "speel"): a Vault video goes to the chosen player; a premium episode without
 * login shows Geen account (QR to Premium, then log in; the episode starts after login).
 */
fun Activity.speel(a: Aflevering, kijk: Kijkgeheugen, rij: List<Aflevering> = emptyList(), start:Long?=null) {
    kijk.markeerGeopend(a)
    if (a.ytId != null) { Spelers.open(this, a.ytId, a.titel, start ?: Ontleden.hervatPositie(kijk.positie(a.id), kijk.duur(a.id)) / 1000); return }
    val doel = if (a.premium && Inlog(this).lees() == null) GeenAccountActivity::class.java else SpelerActivity::class.java
    startActivity(Intent(this, doel).metRij(rij).apply { if(start!=null) putExtra("start",start) }.putExtra("uitVraag",this is VraagActivity).putAflevering(a).putExtra("beeld", a.beeldGroot ?: a.beeld))
}

fun Intent.metRij(rij: List<Aflevering>): Intent = putParcelableArrayListExtra("wachtrij",
    ArrayList(rij.take(10).map { Intent().putAflevering(it).putExtra("beeld",it.beeld) }))

@Suppress("DEPRECATION")
fun Intent.wachtrij(): List<Aflevering> = getParcelableArrayListExtra<Intent>("wachtrij")
    .orEmpty().mapNotNull { it.aflevering() }

fun Intent.putAflevering(a: Aflevering): Intent = putExtra("id", a.id).putExtra("titel", a.titel)
    .putExtra("link", a.link).putExtra("premium", a.premium).putExtra("yt", a.ytId).putExtra("cats",a.categorieen.toIntArray()).putExtra("datum",a.gepubliceerdMs)

fun Intent.aflevering(): Aflevering? = getLongExtra("id", 0L).takeIf { it != 0L }?.let {
    Aflevering(it, getStringExtra("titel").orEmpty(), getStringExtra("link").orEmpty(), getLongExtra("datum",0L), getBooleanExtra("premium", false), getStringExtra("beeld"),samenvatting=getStringExtra("kort").orEmpty(),
        categorieen=getIntArrayExtra("cats")?.toList().orEmpty(), ytId = getStringExtra("yt"))
}

/** Verticale lijst die de rij met focus bovenaan zet, in plaats van hem net in beeld te schuiven. */
class RijenScroll(context: Context) : ScrollView(context) {
    override fun computeScrollDeltaToGetChildRectOnScreen(rect: Rect?) = 0
    fun zetBovenaan(rij: View) = smoothScrollTo(0, rij.top)
}

/**
 * Het hoofdscherm: bovenaan het uitgelicht-paneel van de tegel met focus, daaronder rijen:
 * Verder kijken, Nieuw, Premium en één rij per lopend programma. "Alles van …" en Zoeken openen het rooster.
 */
class HoofdActivity : Activity() {

    private lateinit var site: Site
    private lateinit var kijk: Kijkgeheugen
    private lateinit var inlog: Inlog
    private val plaatjes = Plaatjes()
    private val werker = Executors.newFixedThreadPool(3)
    private val hoofd = Handler(Looper.getMainLooper())

    private inner class Rij(val titel: String, val categorie: Int?, val programma: String?, val sub: String? = null, val vault: Boolean = false) {
        val accent = when { vault -> Accent.VAULT; categorie == Site.CAT_PREMIUM -> Accent.PREMIUM; else -> Accent.VIDEO }
        lateinit var wortel: LinearLayout
        lateinit var lijst: RecyclerView
        lateinit var tegels: TegelAdapter
        var bezig = false
        var klaar = false
    }

    private val voorkeur by lazy { Voorkeuren(this) }
    private fun signatuur() = listOf(voorkeur.waarde("rijen"), voorkeur.taal, inlog.actief("gemini"))
    private var stand: List<Any>? = null
    private val rijen = ArrayList<Rij>()
    private lateinit var scroll: RijenScroll
    private lateinit var rijenVak: LinearLayout
    private lateinit var heroBeeld: ImageView
    private lateinit var heroBlok: LinearLayout
    private lateinit var heroLabel: TextView
    private lateinit var heroTitel: TextView
    private lateinit var heroMeta: TextView
    private lateinit var heroTekst: TextView
    private lateinit var heroSpoor: View
    private lateinit var heroBalk: View
    private lateinit var live: LinearLayout
    private lateinit var liveTitel: TextView
    private lateinit var verder: Rij
    private lateinit var later: Rij
    private var programmasGeladen = false
    private var programmasBezig = false
    private var laatsteFocus: Pair<Aflevering, Rij>? = null
    private var eersteFocus = false
    private var heroVoor: Aflevering? = null
    private var tegelGehad = false
    private val datum = SimpleDateFormat("d MMM", Locale("nl", "NL"))
    private val programmaNamen = HashMap<Int, String>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        inlog = Inlog(this)
        kijk = Kijkgeheugen(this)
        site = (application as GamekingsApp).site
        stand = signatuur()
        bouwScherm()
        verder = voegRijToe(Rij("Verder kijken", null, null))
        later = voegRijToe(Rij("Later kijken", null, null))
        voegRijToe(Rij("Nieuw", Site.CAT_VIDEOS, null, "alles, nieuwste eerst"))
        voegRijToe(Rij("Premium", Site.CAT_PREMIUM, null))
        voegRijToe(Rij("Vault",null,null,if ((application as GamekingsApp).index.ingesteld()) "het YouTube-archief" else "de nieuwste video's van YouTube",vault=true))
        vulVerder()
        rijen.filter { it.categorie != null }.forEach { laad(it) }
        laadProgrammas()
        if (savedInstanceState == null) verwerk(intent) else intent.removeExtra("speel")
    }

    override fun onNewIntent(i: Intent) {
        super.onNewIntent(i)
        setIntent(i)
        verwerk(i)
    }

    private fun verwerk(i: Intent) {
        val item = i.getStringExtra("speel") ?: return
        i.removeExtra("speel")
        Uitvoer.async(application as GamekingsApp,"speel",mapOf("item" to item,"titel" to i.getStringExtra("titel").orEmpty()))
    }

    private fun laadVault(r: Rij) {
        val app = application as GamekingsApp
        r.bezig = true
        werker.execute {
            val uit = runCatching { if(app.index.ingesteld()) app.index.vault(per = 12).items else app.site.gamekings() }
            hoofd.post {
                if (isDestroyed) return@post
                r.bezig = false; r.klaar = uit.isSuccess
                if (!Voorkeuren(this).vaultRijen) { r.klaar = false; return@post }
                uit.onSuccess { r.tegels.vervang(it); r.wortel.visibility = if (it.isEmpty()) View.GONE else View.VISIBLE; focusEerste() }
                    .onFailure { logW("vault-rij: $it") }
            }
        }
    }

    /** LIVE banner: polled every 3 minutes while the home screen is open. */
    private val liveRonde = object : Runnable {
        override fun run() {
            val app = application as GamekingsApp
            if (Voorkeuren(this@HoofdActivity).liveMelding && app.index.ingesteld()) werker.execute {
                val l = runCatching { app.index.live() }.getOrNull()
                hoofd.post {
                    if (isDestroyed) return@post
                    val aan = l?.optBoolean("live") == true
                    if (aan) liveTitel.text = l!!.optJSONObject("youtube")?.optString("titel")?.ifEmpty { null } ?: "Gamekings is nu live"
                    if (aan && live.visibility != View.VISIBLE) logI("live: ${liveTitel.text}")
                    toonLive(aan)
                }
            } else toonLive(false)
            hoofd.postDelayed(this, 180_000)
        }
    }

    /** The bar takes the place of the title block, so that block moves down and drops its summary meanwhile. */
    private fun toonLive(aan: Boolean) {
        live.visibility = if (aan) View.VISIBLE else View.GONE
        heroBlok.translationY = if (aan) dp(50).toFloat() else 0f
        heroTekst.visibility = if (aan) View.GONE else View.VISIBLE
    }

    private fun bouwScherm() {
        // clipChildren aan: een ScrollView wordt door zijn óuder op zijn eigen rand geknipt; zonder dat tekenen
        // weggeschoven rijen over het uitgelichte deel heen (gemeten op een tv, 19-12-2026).
        val wortel = FrameLayout(this).apply { setBackgroundColor(Kleur.ACHTERGROND); clipChildren = true }
        val heroB = dp(620); val heroH = dp(349)
        heroBeeld = ImageView(this).apply { scaleType = ImageView.ScaleType.CENTER_CROP }
        wortel.addView(heroBeeld, FrameLayout.LayoutParams(heroB, heroH, Gravity.TOP or Gravity.END))
        wortel.addView(View(this).apply {
            background = GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
                intArrayOf(Kleur.ACHTERGROND, 0xB30A0A0A.toInt(), 0x000A0A0A))
        }, FrameLayout.LayoutParams(heroB / 2, heroH, Gravity.TOP or Gravity.END).apply { marginEnd = heroB / 2 })
        wortel.addView(View(this).apply {
            background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(0x000A0A0A, Kleur.ACHTERGROND))
        }, FrameLayout.LayoutParams(heroB, heroH - heroH * 55 / 100 + dp(2), Gravity.TOP or Gravity.END).apply { topMargin = heroH * 55 / 100 })
        // Wat links van het beeld valt is gewoon achtergrond; de gradient hierboven loopt er naadloos in over.

        val tekst = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        heroBlok = tekst
        heroLabel = TextView(this).apply { textSize = 12f; typeface = Typeface.create(resources.getFont(R.font.archivonarrow), Typeface.BOLD); letterSpacing = 0.06f; setTextColor(Kleur.TEKST) }
        heroTitel = TextView(this).apply {
            textSize = 24f; typeface = Typeface.create(resources.getFont(R.font.archivonarrow), Typeface.BOLD); setTextColor(Kleur.TEKST); maxLines = 2
            ellipsize = TextUtils.TruncateAt.END; setLineSpacing(0f, 1.05f); setPadding(0, dp(4), 0, dp(4))
        }
        heroMeta = TextView(this).apply { textSize = 13f; setTextColor(0xFFC8C8C8.toInt()) }
        heroTekst = TextView(this).inhoud().apply {
            textSize = 12f; setTextColor(Kleur.GRIJS); maxLines = 2; ellipsize = TextUtils.TruncateAt.END; setPadding(0, dp(6), 0, 0)
            setLineSpacing(0f, 1.15f)
        }
        tekst.addView(heroLabel); tekst.addView(heroTitel); tekst.addView(heroMeta); tekst.addView(heroTekst)
        val balk = FrameLayout(this)
        heroSpoor = View(this).apply { background = vlak(Kleur.SPOOR) }
        heroBalk = View(this).apply { background = vlak(Kleur.GOUD); pivotX = 0f }
        balk.addView(heroSpoor, FrameLayout.LayoutParams(dp(210), dp(3)))
        balk.addView(heroBalk, FrameLayout.LayoutParams(dp(210), dp(3)))
        tekst.addView(balk, LinearLayout.LayoutParams(dp(210), dp(3)).apply { topMargin = dp(12) })
        wortel.addView(tekst, FrameLayout.LayoutParams(dp(500), ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            leftMargin = dp(48); topMargin = dp(92)
        })

        wortel.addView(woordmerk(),
            FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(20)).apply { leftMargin = dp(48); topMargin = dp(30) })
        val chips = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            background = menuBalk()
        }
        val knoppen = listOfNotNull(
            if (inlog.actief("gemini")) "Vraag het Gamekings" to "vraag" else null,
            "Podcast" to "podcast", "Vault" to "vault", "Zoeken" to "zoeken", "Steun" to "steun",
            "Nieuws" to "nieuws", "Instellingen" to "instellingen")
        knoppen.forEachIndexed { i, (label, scherm) ->
            chips.addView((if (scherm=="vraag") actieKnop(label,"vraag_openen") else actieKnop(label,"open_scherm",{ mapOf("scherm" to scherm) })).apply {
                    menuStijl()
                    id = View.generateViewId()
                    // At the ends of the menu the focus stays in the menu instead of dropping to a tile.
                    if (i == 0) nextFocusLeftId = id
                    if (i == knoppen.lastIndex) nextFocusRightId = id
                },
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { if (i > 0) marginStart = dp(1) })
        }
        wortel.addView(android.widget.HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false; addView(chips) },
            FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP or Gravity.END)
                .apply { topMargin = dp(24); leftMargin = dp(172); rightMargin = dp(KLOK_RUIMTE) })

        live = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; visibility = View.GONE
            setPadding(dp(14), dp(10), dp(12), dp(10)); background = vlak(0xFF121212.toInt(), dp(3), Kleur.GOUD)
            addView(TextView(this@HoofdActivity).apply {
                text = "● LIVE"; textSize = 12f; typeface = Typeface.create(resources.getFont(R.font.archivonarrow), Typeface.BOLD); setTextColor(Kleur.TEKST)
                setPadding(dp(8), dp(3), dp(8), dp(3)); background = vlak(0xFFE11E28.toInt())
            })
            val t = LinearLayout(this@HoofdActivity).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(12), 0, dp(12), 0) }
            liveTitel = TextView(this@HoofdActivity).apply { textSize = 15f; typeface = Typeface.create(resources.getFont(R.font.archivonarrow), Typeface.BOLD); setTextColor(Kleur.TEKST); maxLines = 1; ellipsize = TextUtils.TruncateAt.END }
            t.addView(liveTitel)
            t.addView(TextView(this@HoofdActivity).apply { text = "Gamekings is nu live  ·  YouTube en Twitch"; textSize = 11f; setTextColor(Kleur.GRIJS) })
            addView(t, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            addView(actieKnop("Kijken", "live_kijken"))
        }
        wortel.addView(live, FrameLayout.LayoutParams(dp(520), ViewGroup.LayoutParams.WRAP_CONTENT).apply { leftMargin = dp(48); topMargin = dp(76) })

        scroll = RijenScroll(this).apply {
            // Wel knippen op de eigen rand: anders tekenen weggeschoven rijen over het uitgelichte deel heen.
            isVerticalScrollBarEnabled = false; clipChildren = true; clipToPadding = true; isFillViewport = true
            overScrollMode = View.OVER_SCROLL_NEVER
        }
        rijenVak = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; clipChildren = false; clipToPadding = false
            setPadding(0, 0, 0, dp(260))
        }
        scroll.addView(rijenVak)
        wortel.addView(scroll, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT).apply { topMargin = dp(296) })
        setContentView(wortel)
        toonLeeg("Laden…")
    }

    private fun voegRijToe(r: Rij): Rij {
        r.wortel = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; clipChildren = false; clipToPadding = false }
        val kop = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.BOTTOM; setPadding(dp(48), dp(4), 0, dp(4)) }
        kop.addView(TextView(this).apply { text = r.titel; textSize = 15f; typeface = Typeface.create(resources.getFont(R.font.archivonarrow), Typeface.BOLD); setTextColor(Kleur.TEKST); accentStreep(r.accent) })
        r.sub?.let { s -> kop.addView(TextView(this).apply { text = s; textSize = 11f; setTextColor(Kleur.GRIJS); setPadding(dp(9), 0, 0, dp(1)) }) }
        r.wortel.addView(kop)
        val meer = r.categorie?.let { c -> r.titel to { openRooster(c, r.titel) } }
        r.tegels = TegelAdapter(this, plaatjes, kijk, { _, a -> tegelGekozen(r.tegels.items, a, Accent.tegel(r.accent, a)) }, breedte = dp(188), programma = r.programma,
            meer = meer, gefocust = { a -> scroll.zetBovenaan(r.wortel); toonHero(a, r) }, accent = r.accent)
        r.lijst = RecyclerView(this).apply {
            layoutManager = LinearLayoutManager(this@HoofdActivity, LinearLayoutManager.HORIZONTAL, false)
            adapter = r.tegels
            clipChildren = false; clipToPadding = false
            setPadding(dp(42), dp(2), dp(42), dp(10))
            itemAnimator = null
            descendantFocusability = ViewGroup.FOCUS_AFTER_DESCENDANTS
        }
        r.wortel.addView(r.lijst, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        r.wortel.visibility = View.GONE
        val volgorde = voorkeur.rijen
        fun rang(x:Rij) = volgorde.indexOf(x.titel).let { if (it < 0) Int.MAX_VALUE else it }
        val index = rijen.indexOfFirst { rang(it)>rang(r) }.let { if (it<0) rijen.size else it }
        rijenVak.addView(r.wortel, index)
        rijen.add(index,r)
        return r
    }

    private fun openRooster(categorie: Int, titel: String) =
        Uitvoer.async(application as GamekingsApp, "open_alles", mapOf("categorie" to categorie.toString(), "titel" to titel))

    private fun vulVerder() {
        val bewaard=kijk.laterKijken()
        later.tegels.vervang(bewaard)
        later.wortel.visibility=if(bewaard.isNotEmpty() && voorkeur.zichtbaar(later.titel)) View.VISIBLE else View.GONE
        if (!voorkeur.zichtbaar(verder.titel)) return
        val lijst = kijk.verderKijken()
        verder.tegels.vervang(lijst)
        verder.wortel.visibility = if (lijst.isEmpty()) View.GONE else View.VISIBLE
        if (lijst.isNotEmpty()) focusEerste()
    }

    private fun laad(r: Rij) {
        if (!voorkeur.zichtbaar(r.titel)) { r.klaar = true; return }
        val c = r.categorie ?: return
        if (r.bezig || r.klaar) return
        r.bezig = true
        werker.execute {
            val uit = runCatching { site.afleveringen(c, 1, null, perPagina = 12) }
            if(c==Site.CAT_VIDEOS) uit.getOrNull()?.let { p -> runCatching { werker.execute { runCatching { Gegevens.aanvullen(application as GamekingsApp,p.items) } } } }  // refused once the screen is closed
            hoofd.post {
                if (isDestroyed) return@post
                r.bezig = false
                uit.onSuccess { p ->
                    r.klaar = true
                    r.tegels.voegToe(p.items)
                    r.wortel.visibility = if (p.items.isEmpty()) View.GONE else View.VISIBLE
                }.onFailure { e ->
                    Log.w(LOG, "rij ${r.titel} laden mislukt: $e")
                    if (rijen.none { it.wortel.visibility == View.VISIBLE }) toonLeeg(e.zin())
                }
                focusEerste()
            }
        }
    }

    private fun laadProgrammas() {
        if (programmasGeladen || programmasBezig) return
        programmasBezig = true
        werker.execute {
            val uit = runCatching { site.programmas() }
            hoofd.post {
                if (isDestroyed) return@post
                programmasBezig = false
                uit.onSuccess { lijst ->
                    programmasGeladen = true
                    lijst.forEach { programmaNamen[it.id] = it.naam }
                    voorkeur.programmas(lijst.map { it.naam })
                    stand = signatuur()
                    lijst.forEach { p -> laad(voegRijToe(Rij(p.naam, p.id, p.naam))) }
                    Log.i(LOG, "programma's: ${lijst.joinToString { it.naam }}")
                    // Het label van het uitgelichte deel kan nu het programma noemen.
                    laatsteFocus?.let { (a, r) -> heroVoor = null; toonHero(a, r) }
                }.onFailure { e -> Log.w(LOG, "programma's laden mislukt: $e") }
            }
        }
    }

    private fun Throwable.zin() = if (this is Melding) message ?: "Fout" else "Gamekings is niet bereikbaar. Controleer de internetverbinding."

    /**
     * De bovenste rij met inhoud krijgt focus, één keer: pas als de rijen erboven klaar zijn, anders springt de
     * focus naar Premium omdat die toevallig eerder binnen was.
     */
    private fun focusEerste() {
        if (eersteFocus) return
        var r: Rij? = null
        for (x in rijen) {
            if (x.wortel.visibility == View.VISIBLE && x.tegels.items.isNotEmpty()) { r = x; break }
            if (x.categorie != null && !x.klaar && x.bezig) return
        }
        if (r == null) return
        eersteFocus = true
        r.lijst.post { r.lijst.getChildAt(0)?.requestFocus() }
    }

    private fun toonLeeg(zin: String) {
        heroLabel.background = null
        heroLabel.text = ""; heroTitel.text = zin; heroMeta.text = ""; heroTekst.text = ""
        heroSpoor.visibility = View.GONE; heroBalk.visibility = View.GONE
    }

    private fun toonHero(a: Aflevering?, r: Rij) {
        if (a == null) return
        laatsteFocus = a to r
        tegelGehad = true
        if (a == heroVoor) return
        heroVoor = a
        val programma = r.programma ?: a.categorieen.firstNotNullOfOrNull { programmaNamen[it] }
        heroLabel.text = listOfNotNull(programma ?: a.reeks ?: if (a.ytId != null) "Vault" else null, if (a.premium) "Premium" else null)
            .joinToString("  ·  ").uppercase(Locale("nl", "NL"))
        if (heroLabel.text.isEmpty()) heroLabel.background = null else heroLabel.accentStreep(Accent.tegel(r.accent, a))
        heroTitel.inhoud().text = a.titel
        val pos = kijk.positie(a.id); val duur = kijk.duur(a.id)
        val hervat = Ontleden.hervatPositie(pos, duur)
        val nieuw = Ontleden.nieuw(a.gepubliceerdMs, System.currentTimeMillis(), kijk.geopend(a.id))
        heroMeta.text = listOfNotNull(
            if (a.gepubliceerdMs > 0) datum.format(a.gepubliceerdMs) else null,
            if (hervat > 0) Ontleden.resterend(pos, duur).ifEmpty { null } else if (nieuw) "nieuw" else null,
        ).joinToString("  ·  ")
        val elders = Ontleden.verderBij(kijk.stand(a.id), (application as GamekingsApp).indexAdres()?.tv ?: "")
        heroTekst.text = when {
            elders.isNotEmpty() -> elders.replaceFirstChar { it.uppercase() } + ". ▶ speelt verder."
            hervat > 0 -> "Je was op ${Ontleden.tijd(hervat)}. ▶ speelt verder."
            else -> a.samenvatting
        }
        val v = Ontleden.voortgang(pos, duur)
        heroBalk.scaleX = v
        heroSpoor.visibility = if (hervat > 0) View.VISIBLE else View.GONE
        heroBalk.visibility = heroSpoor.visibility
        heroBeeld.alpha = 0.35f
        plaatjes.laad(a.beeldGroot ?: a.tegelBeeld, heroBeeld, dp(620))
        heroBeeld.animate().alpha(1f).setDuration(220).start()
    }

    /**
     * A screen on top at start (joke disclaimer, player question) takes the window focus; on return Android gives it
     * to the first chip. As long as no tile has had focus yet, put it back on the top row.
     */
    override fun onWindowFocusChanged(heeftFocus: Boolean) {
        super.onWindowFocusChanged(heeftFocus)
        if (heeftFocus && !tegelGehad) { eersteFocus = false; focusEerste() }
    }

    override fun onResume() {
        super.onResume()
        if (stand != signatuur()) { recreate(); return }
        val app = application as GamekingsApp
        val v = Voorkeuren(this)
        // First start: the joke disclaimer, then the player question, then nothing anymore.
        if (!v.grapGezien) Uitvoer.async(app, "grap_tonen") else Spelers.vraagAlsNodig(this)
        Updater.misschien(app)
        geheimeRij()
        val vault = rijen.firstOrNull { it.vault }
        if (vault != null) {
            if (!v.vaultRijen) {
                vault.wortel.visibility = View.GONE
                vault.klaar = false
            } else if (!vault.bezig && !vault.klaar) laadVault(vault)
        }
        if (BuildConfig.EIGEN_BUILD) Geheim.toonUitgesteld(this)
        if (app.index.ingesteld() && v.sync) werker.execute {
            val n = runCatching { Sync(this).haal() }.getOrDefault(0)
            if (n > 0) hoofd.post { if (!isDestroyed) { vulVerder(); rijen.forEach { it.tegels.ververs() }; heroVoor = null } }
        }
        hoofd.removeCallbacks(liveRonde); hoofd.post(liveRonde)
        if (::verder.isInitialized) {
            val had = verder.wortel.visibility == View.VISIBLE
            vulVerder()
            if (!had && verder.wortel.visibility == View.VISIBLE) verder.lijst.post { verder.lijst.getChildAt(0)?.requestFocus() }
            rijen.forEach { it.tegels.ververs() }
            heroVoor = null
            // Was er niets bereikbaar bij het starten, probeer opnieuw.
            rijen.filter { it.categorie != null && !it.klaar }.forEach { laad(it) }
            laadProgrammas()
        }
    }

    override fun onPause() { hoofd.removeCallbacks(liveRonde); super.onPause() }

    /** The hidden row, once the Konami code was entered anywhere in the app ([Geheim], 0.2.0.4). */
    private fun geheimeRij() {
        if (Geheim.gevonden && rijen.none { it.titel == "Brievenmaandag" }) laad(voegRijToe(Rij("Brievenmaandag", 32, "Brievenmaandag", "geheime rij")))
    }

    override fun onBackPressed() {
        val bovenste = rijen.firstOrNull { it.wortel.visibility == View.VISIBLE }
        val focus = currentFocus
        val inBovenste = bovenste != null && focus != null && isAfstammeling(focus, bovenste.lijst)
        if (bovenste != null && (!inBovenste || scroll.scrollY > 0)) {
            scroll.smoothScrollTo(0, 0)
            bovenste.lijst.scrollToPosition(0)
            bovenste.lijst.post { bovenste.lijst.getChildAt(0)?.requestFocus() }
            return
        }
        super.onBackPressed()
    }

    private fun isAfstammeling(v: View, ouder: View): Boolean {
        var p: Any? = v
        while (p is View) { if (p === ouder) return true; p = p.parent }
        return false
    }

    override fun onDestroy() {
        werker.shutdownNow()
        plaatjes.close()
        super.onDestroy()
    }
}
