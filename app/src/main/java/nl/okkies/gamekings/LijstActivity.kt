package nl.okkies.gamekings

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.StateListDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import java.util.concurrent.Executors

/** Het rooster: alles van één programma ("Alles van …" op het hoofdscherm), of zoeken (extra "zoeken"). */
class LijstActivity : Activity() {

    private lateinit var site: Site
    private lateinit var kijk: Kijkgeheugen
    private lateinit var inlog: Inlog
    private val plaatjes = Plaatjes()
    private val werker = Executors.newSingleThreadExecutor()
    private val hoofd = Handler(Looper.getMainLooper())

    private lateinit var adapter: TegelAdapter
    private lateinit var raster: RecyclerView
    private lateinit var status: TextView
    private lateinit var zoekveld: EditText
    private val knoppen = HashMap<String, TextView>()

    private var categorie = Site.CAT_VIDEOS
    private var titel = "Alle video's"
    private var zoek: String? = null
    private var reeks: String? = null
    private var pagina = 0
    private var totaal = 1
    private var bezig = false
    private var generatie = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        inlog = Inlog(this)
        kijk = Kijkgeheugen(this)
        site = (application as GamekingsApp).site
        categorie = intent.getIntExtra("categorie", Site.CAT_VIDEOS)
        titel = intent.getStringExtra("titel") ?: "Alle video's"
        reeks = intent.getStringExtra("reeks")?.also { titel = it }
        bouwScherm()
        val q = intent.getStringExtra("q")
        when {
            q != null -> { zoek = q; zoekveld.visibility = View.VISIBLE; zoekveld.setText(q); laadOpnieuw() }
            intent.getBooleanExtra("zoeken", false) -> { status.text = "Typ wat je zoekt en druk op OK."; openZoeken() }
            else -> laadOpnieuw()
        }
    }

    private val accent get() = when {
        intent.getBooleanExtra("zoeken", false) || intent.hasExtra("q") -> Accent.NIEUWS
        reeks != null -> Accent.VAULT
        categorie == Site.CAT_PREMIUM -> Accent.PREMIUM
        else -> Accent.VIDEO
    }

    private fun bouwScherm() {
        val wortel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Kleur.ACHTERGROND)
            setPadding(dp(48), dp(24), dp(48), 0)
        }
        val kop = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(0, 0, dp(KLOK_RUIMTE - 48), 0) }
        kop.addView(TextView(this).apply {
            text = if (intent.getBooleanExtra("zoeken", false)) "Zoeken" else titel
            textSize = 26f; typeface = Typeface.create(resources.getFont(R.font.archivonarrow), Typeface.BOLD); setTextColor(Kleur.TEKST); accentStreep(accent)
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        if (intent.getBooleanExtra("uitVraag",false)) kop.addView(actieKnop("Ongedaan maken", "ongedaan"))
        else if (intent.getBooleanExtra("zoeken",false) && Inlog(this).actief("gemini"))
            kop.addView(actieKnop("Vraag het Gamekings", "vraag_openen"))
        zoekveld = EditText(this).apply {
            hint = "Zoek een aflevering"
            setHintTextColor(Kleur.GRIJS); setTextColor(Kleur.TEKST); textSize = 17f
            isSingleLine = true
            imeOptions = EditorInfo.IME_ACTION_SEARCH
            background = vlak(Kleur.TEGEL, dp(2), Kleur.GOUD)
            setPadding(dp(16), dp(8), dp(16), dp(8))
            visibility = View.GONE
            setOnEditorActionListener { v, actie, e ->
                val enter = e?.keyCode == KeyEvent.KEYCODE_ENTER && e.action == KeyEvent.ACTION_DOWN
                if (actie == EditorInfo.IME_ACTION_SEARCH || actie == EditorInfo.IME_ACTION_DONE || enter) {
                    val t = v.text.toString().trim()
                    if (t.isNotEmpty()) { zoek = t; verbergToetsenbord(); laadOpnieuw() }
                    true
                } else false
            }
        }
        if(intent.getBooleanExtra("zoeken",false)) kop.addView(actieKnop("Telefoon","telefoon",{mapOf("plek" to "zoeken")}))
        kop.addView(zoekveld, LinearLayout.LayoutParams(dp(300), ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(12) })
        listOf("Zoeken" to "zoeken", "Instellingen" to "instellingen").forEach { (naam, scherm) ->
            kop.addView(actieKnop(naam, "open_scherm", { mapOf("scherm" to scherm) }).also { knoppen[naam] = it },
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginStart = dp(10) })
        }
        wortel.addView(kop)
        status = TextView(this).apply { textSize = 15f; setTextColor(Kleur.GRIJS); setPadding(dp(4), dp(10), 0, dp(6)) }
        wortel.addView(status)

        adapter = TegelAdapter(this, plaatjes, kijk, { _, a -> tegelGekozen(adapter.items, a) }, ::laadVolgende, accent = accent,
            programma = intent.getStringExtra("titel")?.takeIf { categorie != Site.CAT_VIDEOS && categorie != Site.CAT_PREMIUM })
        raster = RecyclerView(this).apply {
            layoutManager = GridLayoutManager(this@LijstActivity, 4)
            this.adapter = this@LijstActivity.adapter
            clipToPadding = false
            clipChildren = false
            setPadding(dp(4), dp(12), dp(4), dp(48))
            itemAnimator = null
            descendantFocusability = ViewGroup.FOCUS_AFTER_DESCENDANTS
        }
        wortel.addView(raster, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        setContentView(FrameLayout(this).apply { addView(wortel) })
        markeerKnoppen()
    }

    private fun markeerKnoppen() {
        knoppen["Zoeken"]?.isSelected = zoek != null
    }

    private fun wisZoeken() {
        zoek = null
        zoekveld.visibility = View.GONE
        laadOpnieuw()
    }

    private fun openZoeken() {
        zoekveld.visibility = View.VISIBLE
        zoekveld.requestFocus()
        zoekveld.post { (getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager).showSoftInput(zoekveld, InputMethodManager.SHOW_IMPLICIT) }
    }

    private fun verbergToetsenbord() =
        (getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager).hideSoftInputFromWindow(zoekveld.windowToken, 0)

    private fun zegStatus() {
        val wat = when {
            zoek != null -> "Zoekresultaten voor \"$zoek\"" + if ((application as GamekingsApp).index.ingesteld()) " (site en Vault)" else ""
            reeks != null -> "Vault-reeks, nieuwste eerst"
            else -> "$titel, nieuwste eerst"
        }
        val wie = if (inlog.gebruiker().isNullOrEmpty()) "  ·  nog geen login (Account)" else ""
        status.setTextColor(Kleur.GRIJS)
        status.text = wat + wie
    }

    private fun fout(zin: String) { status.setTextColor(Kleur.ROOD); status.text = zin }

    private fun laadOpnieuw() {
        generatie++
        pagina = 0; totaal = 1; bezig = false
        adapter.vervang(emptyList())
        markeerKnoppen()
        status.setTextColor(Kleur.GRIJS); status.text = "Laden…"
        laadVolgende()
    }

    private fun laadVolgende() {
        if (bezig || pagina >= totaal) return
        bezig = true
        val gen = generatie
        val s = if (zoek != null) Site.CAT_VIDEOS else categorie; val z = zoek; val p = pagina + 1; val rk = reeks
        val index = (application as GamekingsApp).index
        werker.execute {
            // Smart search over site and Vault through the index; without index (or when it fails) the site's own search.
            val uit = when {
                rk != null -> runCatching { index.vault(p, 24, rk) }
                z != null && index.ingesteld() -> runCatching { index.zoek(z, "alle", p) }.recoverCatching { site.afleveringen(s, p, z) }
                else -> runCatching { site.afleveringen(s, p, z) }
            }
            hoofd.post {
                if (gen != generatie || isDestroyed) return@post
                bezig = false
                uit.onSuccess { pag ->
                    pagina = p; totaal = pag.totaalPaginas
                    val eerste = adapter.itemCount == 0
                    adapter.voegToe(pag.items)
                    if (eerste) {
                        if (pag.items.isEmpty()) fout(if (z != null) "Niets gevonden voor \"$z\"." else "Geen afleveringen gevonden.")
                        else { zegStatus(); raster.post { raster.getChildAt(0)?.requestFocus() } }
                    }
                }.onFailure { e ->
                    Log.w(LOG, "lijst laden mislukt: $e")
                    fout(if (e is Melding) e.message ?: "Fout" else "Gamekings is niet bereikbaar. Controleer de internetverbinding.")
                }
            }
        }
    }


    override fun onResume() {
        super.onResume()
        adapter.ververs()
        if (adapter.itemCount > 0) zegStatus()
    }

    override fun onBackPressed() {
        when {
            zoekveld.hasFocus() -> { zoekveld.visibility = View.GONE; knoppen["Zoeken"]?.requestFocus() }
            zoek != null && !intent.getBooleanExtra("zoeken", false) -> wisZoeken()
            else -> super.onBackPressed()
        }
    }

    override fun onDestroy() {
        werker.shutdownNow()
        plaatjes.close()
        super.onDestroy()
    }
}

/**
 * Login invullen op de tv zelf (terugval als de adb-route niet gebruikt is). Komt hij hier vanaf een aflevering
 * (extras van [putAflevering], eventueel "melding"), dan start die aflevering na een geslaagde login vanzelf.
 */
class InlogActivity : Activity() {
    private var voorTelefoon:Site?=null
    override fun onPause() {
        voorTelefoon=(application as GamekingsApp).site
        super.onPause()
    }
    override fun onResume() {
        super.onResume()
        if(voorTelefoon!=null && voorTelefoon!==(application as GamekingsApp).site && Inlog(this).gebruiker()!=null) {
            intent.aflevering()?.let { speel(it,Kijkgeheugen(this),intent.wachtrij(),intent.getLongExtra("start",-1).takeIf { n -> n>=0 }) }
            finish()
        }
    }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val inlog = Inlog(this)
        val wortel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL
            setBackgroundColor(Kleur.ACHTERGROND); setPadding(dp(48), dp(48), dp(48), dp(48))
        }
        fun veld(hint: String, geheim: Boolean) = EditText(this).apply {
            this.hint = hint; setHintTextColor(Kleur.GRIJS); setTextColor(Kleur.TEKST); textSize = 18f; isSingleLine = true
            background = vlak(Kleur.TEGEL, dp(2), Kleur.GRIJS)
            setPadding(dp(16), dp(12), dp(16), dp(12))
            if (geheim) {
                inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD
                typeface = Typeface.DEFAULT
                imeOptions = EditorInfo.IME_ACTION_DONE
            }
        }
        val kop = TextView(this).apply { text = "Gamekings-account"; textSize = 26f; typeface = Typeface.create(resources.getFont(R.font.archivonarrow), Typeface.BOLD); setTextColor(Kleur.GOUD) }
        val uitleg = TextView(this).apply {
            textSize = 16f; setTextColor(Kleur.GRIJS); setPadding(0, dp(8), 0, dp(20))
            text = listOfNotNull(intent.getStringExtra("melding"),
                if (intent.aflevering() != null) "Log in met je Gamekings-account; daarna start de aflevering vanzelf." else null,
                inlog.gebruiker()?.let { "Ingesteld voor $it. Vul opnieuw in om te wijzigen." } ?: "Nog geen login ingesteld.")
                .joinToString("\n")
        }
        wortel.addView(actieKnop("Inloggen met je telefoon","telefoon",{mapOf("plek" to "account")}))
        val gebruiker = veld("E-mail of gebruikersnaam", false).apply { setText(inlog.gebruiker().orEmpty()) }
        val wachtwoord = veld("Wachtwoord", true)
        val melding = TextView(this).apply { textSize = 16f; setTextColor(Kleur.GRIJS); setPadding(0, dp(16), 0, 0) }
        val daarna = intent.aflevering()
        val opslaan = actieKnop("Opslaan en testen", "inloggen", {
            mapOf("gebruiker" to gebruiker.text.toString().trim(), "wachtwoord" to wachtwoord.text.toString()) +
                (daarna?.let { mapOf("item" to it.sleutel, "titel" to it.titel) } ?: emptyMap())
        }, groot = true) {
            logI("login gelukt" + (daarna?.let { ", verder met id=${it.id}" } ?: ""))
            if (daarna != null) finish() else { melding.setTextColor(Color.rgb(120, 200, 120)); melding.text = "Gelukt. Je kunt terug." }
        }
        // Het schermtoetsenbord dekt de knop af: OK/klaar op het wachtwoord logt meteen in.
        wachtwoord.setOnEditorActionListener { _, actie, e ->
            val enter = e?.keyCode == KeyEvent.KEYCODE_ENTER && e.action == KeyEvent.ACTION_DOWN
            if (actie == EditorInfo.IME_ACTION_DONE || enter) {
                (getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager).hideSoftInputFromWindow(wachtwoord.windowToken, 0)
                opslaan.performClick(); true
            } else false
        }
        val breed = LinearLayout.LayoutParams(dp(520), ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(12) }
        wortel.addView(kop); wortel.addView(uitleg)
        wortel.addView(gebruiker, breed); wortel.addView(wachtwoord, LinearLayout.LayoutParams(breed))
        wortel.addView(opslaan, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(24) })
        wortel.addView(melding)
        setContentView(wortel)
        (if (inlog.gebruiker().isNullOrEmpty()) gebruiker else wachtwoord).requestFocus()
    }
}
