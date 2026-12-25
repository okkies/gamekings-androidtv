package nl.okkies.gamekings

import android.app.Activity
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Rect
import android.graphics.drawable.BitmapDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import org.json.JSONArray
import java.util.concurrent.Executors

const val GRAP_NL = "Let op: deze app is voor 100% met AI gemaakt, geprompt terwijl er een kat werd vermaakt met een kattenspeeltje.\n\n" +
    "Modern day luddites worden niet vergoed voor medische complicaties die zij oplopen bij het gebruik van deze app."

/** The joke disclaimer at first start, before the player question. */
class GrapActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val w = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(Kleur.ACHTERGROND); setPadding(dp(120), dp(48), dp(120), dp(48))
        }
        w.addView(woordmerk(), LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(22)).apply { bottomMargin = dp(28) })
        w.addView(tekst(GRAP_NL, 20f, Kleur.TEKST))
        w.addView(actieKnop("Prima", "grap_gezien", groot = true), LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(32) })
        setContentView(w)
        w.getChildAt(2).requestFocus()
    }
}

/** Rows of tiles on a vertical scroll, used by the Vault and Podcast screens. */
private class Rijen(val a: Activity, val plaatjes: Plaatjes, val accent: Int) {
    private val tegels=mutableListOf<TegelAdapter>()
    fun ververs()=tegels.forEach { it.ververs() }
    val vak = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL; setPadding(0, 0, 0, a.dp(200)) }
    val scroll = RijenScroll(a).apply { addView(vak); isVerticalScrollBarEnabled = false }

    fun rij(titel: String, sub: String?, meer: Pair<String, () -> Unit>?, kleur: Int = accent, programma: String? = null): TegelAdapter {
        val w = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL; clipChildren = false }
        val kop = LinearLayout(a).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.BOTTOM; setPadding(a.dp(48), a.dp(6), 0, a.dp(4)) }
        kop.addView(a.kop(titel, 15f).accentStreep(kleur)); sub?.let { kop.addView(a.tekst(it, 11f).apply { setPadding(a.dp(9), 0, 0, a.dp(1)) }) }
        w.addView(kop)
        lateinit var t: TegelAdapter
        t = TegelAdapter(a, plaatjes, Kijkgeheugen(a), { _, x -> a.tegelGekozen(t.items, x, Accent.tegel(kleur, x)) }, breedte = a.dp(188), meer = meer, programma = programma,
            gefocust = { scroll.zetBovenaan(w) }, accent = kleur)
        w.addView(RecyclerView(a).apply {
            layoutManager = LinearLayoutManager(a, LinearLayoutManager.HORIZONTAL, false); adapter = t
            clipChildren = false; clipToPadding = false; setPadding(a.dp(42), a.dp(2), a.dp(42), a.dp(10)); itemAnimator = null
        })
        vak.addView(w)
        tegels.add(t)
        wortels[t] = w
        return t
    }

    private val wortels = HashMap<TegelAdapter, LinearLayout>()
    fun verberg(t: TegelAdapter) { wortels.getValue(t).visibility = android.view.View.GONE }

    /** Fills a row that was hidden while loading. Nothing came in: the heading with a sentence, not an empty row. */
    fun vul(t: TegelAdapter, items: List<Aflevering>, fout: String) {
        val w = wortels.getValue(t)
        if (items.isEmpty()) { w.removeViewAt(1); w.addView(a.tekst(fout, 14f).apply { setPadding(a.dp(48), a.dp(4), a.dp(48), a.dp(14)) }) }
        else t.vervang(items)
        w.visibility = android.view.View.VISIBLE
    }
}

/**
 * The Vault: every Gamekings YouTube video from the index service (without it: the newest ones from the channel feed), newest first, plus one row per series.
 * Playing goes through the player choice; back returns here.
 */
class VaultActivity : Activity() {
    private val plaatjes = Plaatjes()
    private val werker = Executors.newFixedThreadPool(2)
    private val r by lazy { Rijen(this,plaatjes,Accent.VAULT) }
    override fun onResume() { super.onResume(); r.ververs() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val app = application as GamekingsApp
        val wortel = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(Kleur.ACHTERGROND) }
        val kop = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(dp(48), dp(26), dp(KLOK_RUIMTE), dp(14)) }
        kop.addView(woordmerk(), LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(20)))
        kop.addView(kop("Vault", 22f).accentStreep(Accent.VAULT), LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginStart = dp(16) })
        kop.addView(android.view.View(this), LinearLayout.LayoutParams(0, 0, 1f))
        kop.addView(actieKnop("Zoeken", "open_scherm", { mapOf("scherm" to "zoeken") }))
        wortel.addView(kop)
        val status = tekst("Laden…", 14f).apply { setPadding(dp(48), 0, 0, dp(6)) }
        wortel.addView(status)
        wortel.addView(r.scroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        setContentView(wortel)
        val nieuw = r.rij("Nieuw in de Vault", if (app.index.ingesteld()) "het YouTube-archief, nieuwste eerst" else "de nieuwste video's van YouTube", null)
        werker.execute {
            val p = runCatching { if (app.index.ingesteld()) app.index.vault(per = 30) else Pagina(app.site.gamekings(),1) }
            val reeksen = runCatching { if(!app.index.ingesteld()) emptyList() else app.index.reeksen().filter { it.second >= 3 }.take(14) }.getOrDefault(emptyList())
            runOnUiThread {
                if (isDestroyed) return@runOnUiThread
                p.onSuccess { status.visibility = View.GONE; nieuw.voegToe(it.items) }
                    .onFailure { status.setTextColor(Kleur.ROOD); status.text = it.message ?: "Het YouTube-kanaal is niet bereikbaar." }
                reeksen.forEach { (naam, aantal) ->
                    val t = r.rij(naam, "$aantal video's", null)
                    werker.execute { val x = runCatching { app.index.vault(per = 24, reeks = naam).items }.getOrDefault(emptyList()); runOnUiThread { if (!isDestroyed) t.voegToe(x) } }
                }
                r.vak.getChildAt(0)?.post { (r.vak.getChildAt(0) as? ViewGroup)?.getChildAt(1)?.let { (it as RecyclerView).getChildAt(0)?.requestFocus() } }
            }
        }
    }

    override fun onDestroy() { werker.shutdownNow(); plaatjes.close(); super.onDestroy() }
}

/**
 * After an episode: "Vond je hem goed?" (Disqus recommend, one tap, never automatic),
 * Volgende (with a 10 s countdown when that setting is on), the comments of gamekings.tv and a QR to react.
 */
class NaAfleveringActivity : Activity() {
    private val hoofd = Handler(Looper.getMainLooper())
    private var aftellen = 10
    private lateinit var volgende: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val app = application as GamekingsApp
        val item = intent.getStringExtra("item").orEmpty()
        val post = item.removePrefix("gk:").toLongOrNull() ?: 0L
        val titel = intent.getStringExtra("titel").orEmpty()
        val link = intent.getStringExtra("link").orEmpty()
        val wortel = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setBackgroundColor(Kleur.ACHTERGROND); setPadding(dp(48), dp(28), dp(36), dp(24)) }
        val links = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        links.addView(woordmerk(), LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(20)).apply { bottomMargin = dp(30) })
        links.addView(kop(if (intent.getBooleanExtra("afgelopen", false)) "Aflevering afgelopen" else "Reacties", 22f))
        links.addView(tekst(titel, 14f).apply { maxLines = 2; setPadding(0, dp(4), 0, dp(24)) })
        links.addView(kop("Vond je hem goed?", 18f))
        val knoppen = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, dp(12), 0, dp(6)) }
        knoppen.addView(actieKnop("Reageren op je telefoon","telefoon",{mapOf("plek" to "reacties")}))
        volgende = actieKnop("Volgende", "volgende", groot = true) { finish() }
        if (intent.wachtrij().isNotEmpty()) knoppen.addView(volgende, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginStart = dp(14) })
        links.addView(knoppen)
        links.addView(tekst("Schrijf en stem met je eigen Disqus-account op gamekings.tv.",14f))
        wortel.addView(links, LinearLayout.LayoutParams(dp(400), ViewGroup.LayoutParams.MATCH_PARENT))

        val rechts = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(24), dp(20), dp(24), dp(20)); background = vlak(0xFF141414.toInt()) }
        val kopR = kop("Reacties", 18f)
        rechts.addView(kopR)
        rechts.addView(tekst("Van gamekings.tv. Alleen lezen; omhoog/omlaag om te scrollen.", 12f).apply { setPadding(0, dp(2), 0, dp(10)) })
        val lijst = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        rechts.addView(ScrollView(this).apply { addView(lijst); isVerticalScrollBarEnabled = false }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        wortel.addView(rechts, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f).apply { marginStart = dp(24) })
        setContentView(wortel)
        knoppen.getChildAt(0).requestFocus()

        if (post > 0) app.achtergrond.execute {
            val r = runCatching { app.site.reacties(post,link) }
            runOnUiThread {
                if (isDestroyed) return@runOnUiThread
                r.onSuccess { o ->
                    kopR.text = "Reacties  ·  ${o.optInt("aantal")}"
                    val a = o.optJSONArray("reacties") ?: JSONArray()
                    if (a.length() == 0) lijst.addView(tekst("Nog geen reacties. Wees de eerste, via de QR.", 14f))
                    for (i in 0 until a.length()) {
                        val c = a.getJSONObject(i)
                        // Comments are focusable rows so the remote can scroll; upvoting is an action button.
                        val rij = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(10), dp(8), dp(10), dp(8)) }
                        val boven = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
                        boven.addView(kop(c.optString("auteur"), 14f), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                        boven.addView(actieKnop("▲ ${c.optInt("likes")}","telefoon",{mapOf("plek" to "reacties")}))
                        rij.addView(boven)
                        rij.addView(tekst(c.optString("tekst"), 14f, 0xFFD7D7D7.toInt()).inhoud().apply { setPadding(0, dp(4), 0, 0) })
                        lijst.addView(rij)
                    }
                }.onFailure { lijst.addView(tekst("Reacties niet te laden: ${it.message}", 13f, Kleur.ROOD)) }
            }
        } else lijst.addView(tekst("Bij deze video staan de reacties op YouTube.", 13f))

        if (intent.getBooleanExtra("afgelopen", false) && Voorkeuren(this).volgendeAuto && intent.wachtrij().isNotEmpty()) tel()
    }

    /** "Volgende" counts down from 10; any key stops the countdown. */
    private val tik = object : Runnable {
        override fun run() {
            if (!telt || !hasWindowFocus() || isFinishing) { annuleer(); return }
            aftellen--
            if (aftellen <= 0) { annuleer(); volgende.performClick(); return }
            volgende.text = "Volgende ($aftellen)"
            hoofd.postDelayed(this, 1000)
        }
    }
    private var telt = false
    private fun annuleer() {
        if (!telt) return
        telt = false
        hoofd.removeCallbacks(tik)
        volgende.text = "Volgende"
    }
    override fun onPause() { annuleer(); super.onPause() }
    private fun tel() { telt = true; volgende.text = "Volgende ($aftellen)"; hoofd.postDelayed(tik, 1000) }

    override fun dispatchKeyEvent(e: KeyEvent): Boolean {
        if (e.action == KeyEvent.ACTION_DOWN) annuleer()
        return super.dispatchKeyEvent(e)
    }

    override fun onDestroy() { hoofd.removeCallbacksAndMessages(null); super.onDestroy() }
}

/** Grey date in a headline row, dark like the title while the row has the yellow focus. */
private class DatumKleur : android.text.style.CharacterStyle() {
    override fun updateDrawState(tp: android.text.TextPaint) {
        val focus = tp.drawableState?.contains(android.R.attr.state_focused) == true
        tp.color = if (focus) Kleur.ACHTERGROND else Kleur.GRIJS
    }
}

/**
 * The pixel news reader: a 16-bit rocker brings the newest news headlines of
 * gamekings.tv in speech bubbles. Sprite slot: assets/nieuwslezer/<slug>/sheet.png (4 frames of 64×64 in one strip:
 * 0–1 idle, 2–3 talking) + naam.txt; slug from BuildConfig.NIEUWSLEZER, falls back to "riff".
 */
class NieuwsActivity : Activity() {
    private val hoofd = Handler(Looper.getMainLooper())
    private var koppen: List<Nieuwskop> = emptyList()
    private var nr = 0
    private var frame = 0
    private var praat = 0
    private var rust = 0
    private lateinit var figuur: ImageView
    private lateinit var ballon: TextView
    private lateinit var lijst: LinearLayout
    private var frames: List<Bitmap> = emptyList()

    /**
     * Since 0.2.0.1: all headlines in a
     * list, newest first, each with date and time; the rocker reads the focused one in his balloon; OK opens the
     * real article on the tv ([ArtikelActivity]). The Previous/Next buttons are gone; the list does that work.
     */
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val (naam, f) = laadSprite(this)
        frames = f
        val wortel = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(Kleur.ACHTERGROND); setPadding(dp(48), dp(28), dp(48), dp(24)) }
        wortel.addView(woordmerk(), LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(20)))
        val vak = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, dp(20), 0, 0) }

        // Left: balloon above the rocker, both inside the safe area (balloon capped, text wraps).
        val links = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL or Gravity.BOTTOM }
        ballon = TextView(this).apply {
            textSize = 20f; setTextColor(Kleur.ACHTERGROND); typeface = android.graphics.Typeface.MONOSPACE
            setPadding(dp(22), dp(18), dp(22), dp(18)); background = vlak(Kleur.TEKST, dp(4), Kleur.GOUD)
            maxWidth = dp(340); maxLines = 6; ellipsize = android.text.TextUtils.TruncateAt.END
            text = "Even de koppen ophalen…"
        }
        links.addView(ballon, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(16) })
        figuur = ImageView(this).apply { scaleType = ImageView.ScaleType.FIT_CENTER }
        val maat = if ((frames.firstOrNull()?.height ?: 64) > 64) 240 else 200   // more pixels, a bigger stage
        links.addView(figuur, LinearLayout.LayoutParams(dp(maat), dp(maat)))
        links.addView(kop(naam, 16f, Kleur.GOUD))
        vak.addView(links, LinearLayout.LayoutParams(dp(360), ViewGroup.LayoutParams.MATCH_PARENT))

        // Right: the headlines, newest first; scrolls with the remote.
        lijst = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(4), dp(4), dp(4), dp(24)) }
        vak.addView(ScrollView(this).apply { addView(lijst); isVerticalScrollBarEnabled = false; clipToPadding = false },
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f).apply { marginStart = dp(24) })
        wortel.addView(vak, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        setContentView(wortel)
        Uitvoer.nieuws = this
        hoofd.post(anim)
        val app = application as GamekingsApp
        app.achtergrond.execute {
            val r = runCatching {
                val berichten=app.site.nieuws()
                if(System.currentTimeMillis()-(berichten.firstOrNull()?.gepubliceerdMs ?: 0)>48*3600000L)
                    app.site.afleveringen(Site.CAT_VIDEOS,1,null,8).items.map { Nieuwskop(it.titel,it.link,it.gepubliceerdMs) }.ifEmpty { berichten }
                else berichten
            }
            runOnUiThread { r.onSuccess { koppen = it; nr = 0; bouwLijst() }.onFailure { ballon.text = "Geen nieuws te halen. ${it.message ?: ""}" } }
        }
    }

    private fun bouwLijst() {
        lijst.removeAllViews()
        if (koppen.isEmpty()) { ballon.text = "Geen nieuws vandaag."; return }
        koppen.forEachIndexed { i, k ->
            val wanneer = Ontleden.wanneer(k.gepubliceerdMs)
            val tekst = android.text.SpannableStringBuilder().apply {
                if (wanneer.isNotEmpty()) {
                    append(wanneer, DatumKleur(), android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                    setSpan(android.text.style.RelativeSizeSpan(0.8f), 0, length, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                    append("\n")
                }
                append(k.titel)
            }
            // Each row is an action button ("nieuws_lezen" opens the focused headline), styled as a list row.
            val rij = actieKnop(k.titel, "nieuws_lezen").inhoud().apply {
                text = tekst; gravity = Gravity.START or Gravity.CENTER_VERTICAL
                setPadding(dp(16), dp(10), dp(16), dp(12))
                onFocusChangeListener = View.OnFocusChangeListener { _, f -> if (f) { nr = i; toon() } }
            }
            lijst.addView(rij, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(4) })
        }
        lijst.getChildAt(0)?.requestFocus()
        toon()
    }

    /** 2 idle frames slowly, 2 talking frames while a new headline appears: minimal movement. */
    private val anim = object : Runnable {
        override fun run() {
            if (frames.size >= 4) {
                // idle: frame 0, now and then frame 1 (a blink of the optics); talking: frames 2–3
                rust++
                frame = if (praat > 0) { praat--; 2 + (praat % 2) } else if (rust % 7 == 0) 1 else 0
                figuur.setImageDrawable(BitmapDrawable(resources, frames[frame]).apply { paint.isFilterBitmap = false })
            }
            hoofd.postDelayed(this, if (praat > 0) 180 else 700)
        }
    }

    private fun toon() {
        val k = koppen.getOrNull(nr) ?: return
        ballon.text = k.titel
        praat = 10
    }

    /** API "nieuws_volgende/vorige": move the focus in the list (the rocker follows the focus). */
    fun stap(d: Int) { if (koppen.isNotEmpty()) { nr = (nr + d + koppen.size) % koppen.size; lijst.getChildAt(nr)?.requestFocus(); toon() } }

    /** Opens the focused headline as the real page on the tv: one visit, only on this explicit choice. */
    fun lees() {
        val k = koppen.getOrNull(nr) ?: return
        startActivity(ArtikelActivity.intent(this, k.link, k.titel))
    }

    override fun onDestroy() { hoofd.removeCallbacksAndMessages(null); if (Uitvoer.nieuws === this) Uitvoer.nieuws = null; super.onDestroy() }

    companion object {
        /** Loads the sprite sheet from the slot; a wrong or missing sheet falls back to the built-in Riff. */
        fun laadSprite(ctx: Context): Pair<String, List<Bitmap>> {
            fun probeer(slug: String): Pair<String, List<Bitmap>>? = runCatching {
                val sheet = ctx.assets.open("nieuwslezer/$slug/sheet.png").use { BitmapFactory.decodeStream(it) }
                // Four square frames side by side, 32–256 px each (64 = the first Riff, 128 = VGA Riff since 0.2.0.1).
                val h = sheet.height
                if (sheet.width != 4 * h || h !in 32..256) return null
                val naam = runCatching { ctx.assets.open("nieuwslezer/$slug/naam.txt").bufferedReader().readLine().trim() }.getOrDefault(slug)
                naam to (0 until 4).map { Bitmap.createBitmap(sheet, it * h, 0, h, h) }
            }.getOrNull()
            return probeer(BuildConfig.NIEUWSLEZER) ?: probeer("riff") ?: ("Riff" to emptyList())
        }
    }
}

/**
 * App icon picker: the current logo plus older logos Gamekings itself used, each an activity-alias
 * with its own icon and banner. Only one alias is enabled at a time.
 */
object Iconen {
    const val STANDAARD = "blok"

    /** id → (alias class name, label). "blok" is the default launcher alias (2017–now). */
    val LIJST: List<Triple<String, String, String>> = listOf(
        Triple("blok", ".IcoonBlok", "Huidig logo (2017–nu)"),
        Triple("huidig", ".IcoonHuidig", "G (2016)"),
        Triple("blokgeel", ".IcoonBlokGeel", "Geel (2017)"),
        Triple("script", ".IcoonScript", "Game KINGS (2011–2017)"),
    ) + Eigen.iconen
    val IDS: List<String> get() = LIJST.map { it.first }

    fun naam(id: String) = LIJST.firstOrNull { it.first == id }?.third ?: LIJST.first().third

    /** Header logo per choice (cut from the banner, so the same official artwork); "huidig" = the vector wordmark. */
    fun kop(id: String) = when (id) {
        "blok" -> R.drawable.kop_blok; "huidig" -> R.drawable.woordmerk
        "blokgeel" -> R.drawable.kop_blokgeel; "script" -> R.drawable.kop_script
        else -> Eigen.beeld(id) ?: R.drawable.kop_blok
    }

    /** Picture for the picker: the alias's own banner, exactly what the home screen shows. */
    fun banner(id: String) = when (id) {
        "blok" -> R.drawable.banner_blok; "huidig" -> R.drawable.banner
        "blokgeel" -> R.drawable.banner_blokgeel; "script" -> R.drawable.banner_script
        else -> Eigen.beeld(id) ?: R.drawable.banner_blok
    }

    /** Two-line logos need twice the header height to stay readable. */
    fun gestapeld(id: String) = id != "huidig"

    /** True while the old aliases still have to be switched off (done when the app goes to the background). */
    @Volatile var opruimen = false

    /**
     * Enables the chosen alias now; the others go off only when the app leaves the screen ([ruimOp] from
     * GamekingsApp). Disabling the alias the running task was started from makes Android close the app on the
     * spot when picking a logo.
     */
    @Synchronized
    fun zet(ctx: Context, id: String) {
        val doel = LIJST.firstOrNull { it.first == id } ?: throw ActieFout("onbekend icoon $id")
        ctx.packageManager.setComponentEnabledSetting(ComponentName(ctx, ctx.packageName + doel.second),
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED, PackageManager.DONT_KILL_APP)
        Voorkeuren(ctx).icoon = id
        opruimen = true
        logI("icoon gezet: $id")
        if (!(ctx.applicationContext as GamekingsApp).inBeeld()) ruimOp(ctx)
    }

    /** Switch off every alias except the chosen one; never zero launcher entries (the new one is on first). */
    @Synchronized
    fun ruimOp(ctx: Context) {
        if (!opruimen) return
        val id = Voorkeuren(ctx).icoon.takeIf { it in IDS } ?: STANDAARD
        val pm = ctx.packageManager
        val gelukt = runCatching {
            fun naam(alias: String) = ComponentName(ctx,ctx.packageName + alias)
            val doel = naam(LIJST.single { it.first == id }.second)
            check(pm.getComponentEnabledSetting(doel) == PackageManager.COMPONENT_ENABLED_STATE_ENABLED)
            for ((keuze,alias) in LIJST) if (keuze != id) {
                val component = naam(alias)
                if (pm.getComponentEnabledSetting(component) != PackageManager.COMPONENT_ENABLED_STATE_DISABLED) {
                    pm.setComponentEnabledSetting(component,PackageManager.COMPONENT_ENABLED_STATE_DISABLED,PackageManager.DONT_KILL_APP)
                }
                check(pm.getComponentEnabledSetting(component) == PackageManager.COMPONENT_ENABLED_STATE_DISABLED)
            }
        }.isSuccess
        opruimen = !gelukt
        if (gelukt) logI("icoon opgeruimd: alleen $id aan") else logW("icoon nog niet opgeruimd, later opnieuw")
    }

    /** At start: the chosen alias on; the rest goes off when the app leaves the screen (after an update, say). */
    @Synchronized
    fun herstel(ctx: Context) = runCatching {
        val id = Voorkeuren(ctx).icoon.takeIf { it in IDS } ?: STANDAARD
        val pm = ctx.packageManager
        fun naam(alias: String) = ComponentName(ctx, ctx.packageName + alias)
        val doel = naam(LIJST.first { it.first == id }.second)
        if (pm.getComponentEnabledSetting(doel) != PackageManager.COMPONENT_ENABLED_STATE_ENABLED) {
            pm.setComponentEnabledSetting(doel, PackageManager.COMPONENT_ENABLED_STATE_ENABLED, PackageManager.DONT_KILL_APP)
        }
        if (LIJST.any { (keuze, alias) ->
            keuze != id && pm.getComponentEnabledSetting(naam(alias)) != PackageManager.COMPONENT_ENABLED_STATE_DISABLED
        }) opruimen = true
    }
}

class IcoonKeuzeActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val w = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(Kleur.ACHTERGROND); setPadding(dp(48), dp(48), dp(48), dp(40)) }
        w.addView(kop("App-icoon", 26f))
        w.addView(tekst("Het huidige logo of een oud logo dat Gamekings zelf gebruikte. Op het thuisscherm wisselt het icoon zodra je de app verlaat.", 14f)
            .apply { setPadding(0, dp(8), 0, dp(20)) })
        val rij = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val nu = Voorkeuren(this).icoon
        Iconen.LIJST.forEach { (id, _, label) ->
            rij.addView(actieKaart(Iconen.banner(id), label, id == nu, "zet_icoon", { mapOf("icoon" to id) }) { finish() },
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(14) })
        }
        w.addView(android.widget.HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false; addView(rij) })
        setContentView(w)
        (rij.getChildAt(Iconen.IDS.indexOf(nu).coerceAtLeast(0)) ?: rij.getChildAt(0))?.requestFocus()
    }
}

/** One screen with a row per show, as on gamekings.tv/podcast. The episodes are the videos of that show. */
class PodcastActivity : Activity() {
    private class Show(val naam: String, val categorie: Int)
    private val shows = listOf(Show("Einde van de Week Live", 31), Show("Brievenmaandag", 32), Show("Gamekings Daily", 16085))
    private val nerd = Show("Nerd Culture", 14931)
    private val beelden = Plaatjes()
    private val werker = Executors.newFixedThreadPool(4)
    private val r by lazy { Rijen(this, beelden, Accent.NIEUWS) }
    private lateinit var info: TextView
    private var gedrukt = false

    override fun onResume() { super.onResume(); r.ververs() }
    override fun onDestroy() { werker.shutdownNow(); beelden.close(); super.onDestroy() }
    override fun dispatchKeyEvent(e: KeyEvent): Boolean {
        if (e.action == KeyEvent.ACTION_DOWN && r.vak.hasFocus()) gedrukt = true
        return super.dispatchKeyEvent(e)
    }

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        info = tekst("Laden…", 14f).apply { setPadding(dp(48), 0, 0, dp(6)) }
        setContentView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Kleur.ACHTERGROND)
            addView(LinearLayout(context).apply {
                gravity = Gravity.CENTER_VERTICAL; setPadding(dp(48), dp(26), dp(KLOK_RUIMTE), dp(14))
                addView(woordmerk(), LinearLayout.LayoutParams(-2, dp(20)))
                addView(kop("Podcast", 22f).accentStreep(Accent.NIEUWS), LinearLayout.LayoutParams(-2, -2).apply { marginStart = dp(16) })
            })
            addView(info)
            addView(r.scroll)
        })
        val site = (application as GamekingsApp).site
        for (s in shows) {
            val rij = r.rij(s.naam, null, alles(s), programma = s.naam).also { r.verberg(it) }
            werker.execute {
                val uit = runCatching { site.afleveringen(s.categorie, 1, null, 24).items }.getOrDefault(emptyList())
                klaar { r.vul(rij, uit, FOUT) }
            }
        }
        val youtube = r.rij(nerd.naam, "Nieuw op YouTube", null, Accent.VIDEO).also { r.verberg(it) }
        val alle = r.rij(nerd.naam, "Afleveringen", alles(nerd), Accent.VIDEO).also { r.verberg(it) }
        werker.execute {
            val kanaal = runCatching { site.nerd() }.getOrDefault(emptyList())
            val opSite = runCatching { site.afleveringen(nerd.categorie, 1, null, 100).items }.getOrDefault(emptyList())
            // The same episode on gamekings.tv knows the comments and the watch progress, so prefer that one.
            val nummer = Regex("#[0-9]+")
            val recent = kanaal.map { y -> nummer.find(y.titel)?.value?.let { nr -> opSite.firstOrNull { nummer.find(it.titel)?.value == nr } } ?: y }.distinctBy { it.id }
            klaar { r.vul(youtube, recent, FOUT); r.vul(alle, opSite, FOUT) }
        }
    }

    private fun alles(s: Show) = s.naam to {
        Uitvoer.async(application as GamekingsApp, "open_alles", mapOf("categorie" to s.categorie.toString(), "titel" to s.naam))
    }

    private fun klaar(toon: () -> Unit) = runOnUiThread {
        if (isDestroyed) return@runOnUiThread
        info.visibility = android.view.View.GONE
        toon()
        // Rows arrive in any order: the top one keeps the focus until the viewer presses a key.
        r.vak.postDelayed({ if (!gedrukt && !isDestroyed) r.vak.requestFocus(android.view.View.FOCUS_DOWN) }, 60)
    }

    private companion object { const val FOUT = "Deze rij laadt nu niet. Ga terug en probeer het opnieuw." }
}
