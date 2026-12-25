package nl.okkies.gamekings

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.StateListDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import org.json.JSONObject

/**
 * The only place where buttons get a click handler (CatalogusTest checks this): every button runs an action from
 * [Catalogus], so the local API can do exactly what a button does.
 */
fun Activity.actieKnop(
    label: String, actie: String, args: () -> Map<String, String> = { emptyMap() }, groot: Boolean = false,
    klaar: (JSONObject) -> Unit = {},
): TextView = TextView(this).apply {
    require(actie in Catalogus.NAMEN) { "onbekende actie $actie" }
    text = label
    gravity = Gravity.CENTER
    isFocusable = true
    knopStijl(groot)
    setOnClickListener { Uitvoer.async(application as GamekingsApp, actie, args(), klaar = klaar) }
    tag = actie
}

/** [actieKnop] as a picture card: image, label under it, gold focus ring; [gekozen] = check mark and "In gebruik". */
fun Activity.actieKaart(
    beeld: Int, label: String, gekozen: Boolean, actie: String, args: () -> Map<String, String> = { emptyMap() },
    klaar: (JSONObject) -> Unit = {},
): LinearLayout = LinearLayout(this).apply {
    require(actie in Catalogus.NAMEN) { "onbekende actie $actie" }
    orientation = LinearLayout.VERTICAL
    gravity = Gravity.CENTER_HORIZONTAL
    isFocusable = true
    setPadding(dp(10), dp(10), dp(10), dp(12))
    background = StateListDrawable().apply {
        addState(intArrayOf(android.R.attr.state_focused), vlak(Kleur.TEGEL, dp(4), Kleur.GOUD))
        addState(intArrayOf(), vlak(Kleur.TEGEL, if (gekozen) dp(2) else 0, Kleur.GRIJS))
    }
    addView(ImageView(context).apply { setImageResource(beeld); scaleType = ImageView.ScaleType.FIT_CENTER; contentDescription = label },
        LinearLayout.LayoutParams(dp(180), dp(101)))
    addView(TextView(context).apply {
        text = if (gekozen) "✓ $label" else label; textSize = 20f; typeface = resources.getFont(R.font.leaguegothic); isAllCaps = true
        setTextColor(if (gekozen) Kleur.GOUD else Kleur.TEKST); gravity = Gravity.CENTER; setPadding(0, dp(10), 0, 0)
    }, LinearLayout.LayoutParams(dp(180), ViewGroup.LayoutParams.WRAP_CONTENT))
    addView(TextView(context).apply {
        text = if (gekozen) "In gebruik" else " "; textSize = 12f; setTextColor(Kleur.GRIJS); gravity = Gravity.CENTER
    }, LinearLayout.LayoutParams(dp(180), ViewGroup.LayoutParams.WRAP_CONTENT))
    setOnClickListener { Uitvoer.async(application as GamekingsApp, actie, args(), klaar = klaar) }
    tag = actie
}

/** A tile click in a row = the action "speel"; the items after it become the queue for "volgende". */
fun Activity.tegelGekozen(lijst: List<Aflevering>, a: Aflevering, accent: Int = Accent.van(a)) {
    val i = lijst.indexOfFirst { it.id == a.id }
    val rij = if (i >= 0) lijst.drop(i + 1).filter { it.ytId == null }.take(10) else emptyList()
    startActivity(Intent(this,AfleveringPagina::class.java).putAflevering(a).metRij(rij)
        .putExtra("accent",accent).putExtra("beeld",a.beeldGroot ?: a.beeld).putExtra("datum",a.gepubliceerdMs).putExtra("kort",a.samenvatting.take(2000)))
}

fun Context.kop(t: String, grootte: Float = 26f, kleur: Int = Kleur.TEKST) = TextView(this).apply {
    text = t; textSize = grootte; typeface = if (grootte >= 20f) resources.getFont(R.font.leaguegothic) else Typeface.create(resources.getFont(R.font.archivonarrow), Typeface.BOLD); setTextColor(kleur)
}

fun Context.tekst(t: String, grootte: Float = 15f, kleur: Int = Kleur.GRIJS) = TextView(this).apply {
    text = t; textSize = grootte; typeface = resources.getFont(R.font.archivonarrow); setTextColor(kleur); setLineSpacing(0f, 1.15f)
}

fun Context.woordmerk(): ImageView = KopLogo(this)

/**
 * The header logo: follows the logo chosen in the icon picker, not only the launcher icon.
 * The caller's height is the base; stacked logos get twice that. Re-checked whenever the screen becomes visible,
 * so going back from the picker shows the new logo.
 */
class KopLogo(ctx: Context) : ImageView(ctx) {
    private var basis = 0
    private var getoond: String? = null

    init { adjustViewBounds = true; contentDescription = "Gamekings"; ververs() }

    override fun setLayoutParams(params: ViewGroup.LayoutParams?) {
        if (basis == 0 && params != null && params.height > 0) basis = params.height
        super.setLayoutParams(params)
        getoond = null
        ververs()
    }

    override fun onWindowVisibilityChanged(visibility: Int) {
        super.onWindowVisibilityChanged(visibility)
        if (visibility == View.VISIBLE) ververs()
    }

    private fun ververs() {
        val id = Voorkeuren(context).icoon
        if (id == getoond) return
        getoond = id
        setImageResource(Iconen.kop(id))
        val lp = layoutParams ?: return
        if (basis > 0) {
            val h = if (Iconen.gestapeld(id)) basis * 2 else basis
            if (lp.height != h) { lp.height = h; requestLayout() }
        }
    }
}

/** QR code as a bitmap, black on white, with a quiet zone (zxing, Apache-2.0); made on the device, no network. */
fun qr(tekst: String, px: Int): Bitmap {
    val m = QRCodeWriter().encode(tekst, BarcodeFormat.QR_CODE, px, px,
        mapOf(EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M, EncodeHintType.MARGIN to 2))
    val pixels = IntArray(px * px) { if (m.get(it % px, it / px)) Color.BLACK else Color.WHITE }
    return Bitmap.createBitmap(pixels, px, px, Bitmap.Config.RGB_565)
}

fun Context.qrBeeld(url: String, dpGrootte: Int) = ImageView(this).apply {
    setImageBitmap(qr(url, dp(dpGrootte)))
    background = vlak(Color.WHITE)
    setPadding(dp(6), dp(6), dp(6), dp(6))
    contentDescription = "QR-code naar ${url.substringBefore('#')}"   // The part after # is a one-time key.
}

const val DISCLAIMER = "Onofficiële fan-app, gemaakt door een kijker. Er gaat geen geld, commissie of affiliate naar de maker: " +
    "elke aankoop en elk Premium-abonnement gaat rechtstreeks naar Gamekings."

const val PREMIUM_URL = "https://www.gamekings.tv/get-premium/"
const val SHOP_URL = "https://gamekingsmerch.myshopify.com/"

/**
 * A simple panel: title, lines, optionally a QR and/or one big text (pairing code), and "Terug".
 * Used for Diagnose, Disqus koppelen, AI koppelen, Update and messages.
 */
class Paneel : Activity() {
    companion object {
        fun intent(ctx: Context, titel: String, regels: List<String>, qrUrl: String?, groot: String? = null,
                   knoppen: List<Pair<String, String>> = emptyList()): Intent =
            Intent(ctx, Paneel::class.java).putExtra("titel", titel).putExtra("regels", regels.toTypedArray())
                .putExtra("qr", qrUrl).putExtra("groot", groot)
                .putExtra("knop_labels", knoppen.map { it.first }.toTypedArray()).putExtra("knop_acties", knoppen.map { it.second }.toTypedArray())
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (intent.getStringExtra("titel") == "Often imitated, never duplicated." && Eigen.toon(this)) return
        val wortel = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(Kleur.ACHTERGROND); setPadding(dp(64), dp(48), dp(64), dp(48))
        }
        val links = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        links.addView(woordmerk(), LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(20)).apply { bottomMargin = dp(24) })
        links.addView(kop(intent.getStringExtra("titel").orEmpty(), 28f))
        intent.getStringExtra("groot")?.let { links.addView(kop(it, 56f, Kleur.GOUD).apply { letterSpacing = 0.2f; setPadding(0, dp(12), 0, dp(4)) }) }
        intent.getStringArrayExtra("regels")?.forEach { links.addView(tekst(it, 16f).apply { setPadding(0, dp(8), 0, 0) }) }
        val knoppen = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, dp(28), 0, 0) }
        val labels = intent.getStringArrayExtra("knop_labels").orEmpty(); val acties = intent.getStringArrayExtra("knop_acties").orEmpty()
        labels.indices.forEach { i ->
            knoppen.addView(actieKnop(labels[i], acties[i], groot = true), LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(16) })
        }
        knoppen.addView(actieKnop("Terug", "terug", groot = true))
        links.addView(knoppen)
        wortel.addView(links, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        intent.getStringExtra("qr")?.takeIf { it.isNotEmpty() }?.let { url ->
            val r = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL }
            r.addView(qrBeeld(url, 220))
            r.addView(tekst(url.removePrefix("https://").removePrefix("http://"), 12f).apply { setPadding(0, dp(10), 0, 0); maxWidth = dp(260) })
            wortel.addView(r, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginStart = dp(48) })
        }
        setContentView(wortel)
        (knoppen.getChildAt(0) ?: knoppen).requestFocus()
    }
}

/** No login yet and a Premium tile was chosen: QR to Premium, then log in; the episode starts after login. */
class GeenAccountActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val a = intent.aflevering()
        val wortel = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; setBackgroundColor(Kleur.ACHTERGROND); setPadding(dp(48), dp(36), dp(48), dp(36))
        }
        val links = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        links.addView(woordmerk(), LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(20)).apply { bottomMargin = dp(40) })
        if (a != null) {
            val (kader, beeld) = beeld169()
            links.addView(kader, LinearLayout.LayoutParams(dp(360), ViewGroup.LayoutParams.WRAP_CONTENT))
            intent.getStringExtra("beeld")?.let { Plaatjes().laad(it, beeld, dp(360)) }
            links.addView(kop(a.titel, 18f).apply { maxLines = 2; setPadding(0, dp(14), 0, dp(4)); maxWidth = dp(360) })
            links.addView(tekst("Deze aflevering is alleen voor Premium-leden.", 13f))
        }
        wortel.addView(links, LinearLayout.LayoutParams(dp(400), ViewGroup.LayoutParams.WRAP_CONTENT))
        val rechts = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(32), dp(60), 0, 0) }
        rechts.addView(kop("Nog geen Premium?", 24f))
        rechts.addView(tekst("Scan met je telefoon en sluit het af op gamekings.tv.", 14f).apply { setPadding(0, dp(6), 0, dp(14)) })
        val qrRij = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        qrRij.addView(qrBeeld(PREMIUM_URL, 150))
        qrRij.addView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding(dp(18), dp(8), 0, 0)
            addView(kop("gamekings.tv/get-premium", 15f, Kleur.GOUD))
            addView(tekst("Daarna hier inloggen; de aflevering start dan vanzelf.", 13f).apply { setPadding(0, dp(8), 0, 0); maxWidth = dp(260) })
        })
        rechts.addView(qrRij)
        rechts.addView(kop("Heb je al een account?", 17f).apply { setPadding(0, dp(28), 0, dp(12)) })
        val knoppen = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        knoppen.addView(actieKnop("Inloggen", "inloggen_openen", { a?.let { mapOf("item" to it.sleutel, "titel" to it.titel) } ?: emptyMap() },
            groot = true) { finish() })
        knoppen.addView(actieKnop("Terug", "terug", groot = true), LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginStart = dp(16) })
        rechts.addView(knoppen)
        wortel.addView(rechts, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        setContentView(wortel)
        knoppen.getChildAt(0).requestFocus()
    }
}

/** Support Gamekings: Premium, shop and a featured product, all via QR; nothing is paid in the app. */
class SteunActivity : Activity() {
    private val makers by lazy { org.json.JSONArray(assets.open("makers.json").bufferedReader().use { it.readText() }) }
    fun toonMaker(nr:Int) {
        val m=makers.getJSONObject(nr)
        val url=m.getString("kanaal")
        if(url.startsWith("https://www.twitch.tv/"))
            startActivity(Paneel.intent(this,m.getString("naam"),listOf(url),url))
    }
    private fun makersRij():View {
        val rij=LinearLayout(this)
        for(i in 0 until makers.length()) {
            val m=makers.getJSONObject(i)
            val naam=m.getString("naam")
            val kaart=actieKnop(naam,"maker_tonen",{mapOf("nr" to i.toString())}).apply {
                maxLines=1; ellipsize=android.text.TextUtils.TruncateAt.END
                contentDescription=naam+" · Twitch"
                setPadding(dp(6),dp(10),dp(6),dp(10))
                compoundDrawablePadding=dp(8)
            }
            val foto=object:ImageView(this) {
                override fun setImageBitmap(bm:Bitmap?) {
                    val beeld=bm?.let { android.graphics.drawable.BitmapDrawable(resources,it) }
                    beeld?.setBounds(0,0,dp(82),dp(82))
                    kaart.setCompoundDrawables(null,beeld,null,null)
                }
            }
            plaatjes.laad(m.getString("foto"),foto,dp(90))
            rij.addView(kaart,LinearLayout.LayoutParams(dp(184),dp(138)).apply { marginEnd=dp(12) })
        }
        return android.widget.HorizontalScrollView(this).apply { addView(rij) }
    }
    private var foto: ImageView? = null
    private val plaatjes = Plaatjes()
    fun maakFoto() {
        if (!Inlog(this).actief("merch")) return
        val b = (foto?.drawable as? android.graphics.drawable.BitmapDrawable)?.bitmap ?: throw ActieFout("Foto nog niet geladen")
        (application as GamekingsApp).product = b
        startActivity(Intent(this,FotoActivity::class.java))
    }
    override fun onDestroy() {
        plaatjes.close()
        (application as GamekingsApp).product = null
        super.onDestroy()
    }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val app = application as GamekingsApp
        val wortel = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(Kleur.ACHTERGROND); setPadding(dp(48), dp(28), dp(48), dp(20)) }
        wortel.addView(woordmerk(), LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(20)))
        wortel.addView(kop("Steun Gamekings", 26f).apply { setPadding(0, dp(18), 0, dp(2)) })
        wortel.addView(tekst("Kopen gaat op je telefoon: scan de code. In de app wordt niets betaald.", 14f))
        val kaarten = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, dp(18), 0, dp(14)) }
        fun kaart(titel: String, regels: String, url: String, label: String, beeld: String?): LinearLayout {
            val k = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL; isFocusable = true; setPadding(dp(16), dp(16), dp(16), dp(16))
                background = StateListDrawable().apply {
                    addState(intArrayOf(android.R.attr.state_focused), vlak(Kleur.TEGEL, dp(3), Kleur.GOUD))
                    addState(intArrayOf(), vlak(Kleur.TEGEL))
                }
            }
            if (beeld != null) {
                // Fixed height: a 16:9 picture at full card width pushed the QR over the bottom edge (measured 0.2.0).
                val b = android.widget.ImageView(this).apply { scaleType = android.widget.ImageView.ScaleType.CENTER_CROP; background = vlak(Kleur.TEGEL); clipToOutline = true }
                k.addView(b, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(96)))
                foto = b
                plaatjes.laad(beeld, b, dp(260))
            }
            k.addView(kop(titel, 17f).apply {
                if (url == PREMIUM_URL) background = context.knopVlak(premium = true)
                val zij = if (url == PREMIUM_URL) dp(6) else 0
                setPadding(zij, dp(6), zij, dp(10))
            })
            k.addView(tekst(regels, 13f))
            val onder = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.BOTTOM; setPadding(0, dp(12), 0, 0) }
            onder.addView(tekst(label, 12f, Kleur.GOUD), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            onder.addView(qrBeeld(url, 96))
            k.addView(View(this), LinearLayout.LayoutParams(1, 0, 1f))
            k.addView(onder)
            return k
        }
        val lp = { LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f).apply { marginEnd = dp(16) } }
        kaarten.addView(kaart("Gamekings Premium", "Alle premium-afleveringen en meer.", PREMIUM_URL, "gamekings.tv/\nget-premium", null), lp())
        kaarten.addView(kaart("Gamekings Shop", "Shirts, caps en meer.\nPrijs en voorraad uit de shop zelf.", SHOP_URL, "gamekingsmerch.\nmyshopify.com", null), lp())
        val uitgelicht = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        kaarten.addView(uitgelicht, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f))
        wortel.addView(kaarten, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(365)))
        wortel.addView(kop("Steun de makers",19f,Kleur.GOUD).apply { setPadding(0,dp(10),0,dp(8)) })
        wortel.addView(makersRij())
        wortel.addView(tekst(DISCLAIMER, 12f))
        setContentView(android.widget.ScrollView(this).apply { addView(wortel) })
        kaarten.getChildAt(0).requestFocus()
        val sessie=app.site
        if(Inlog(this).gebruiker()!=null) app.achtergrond.execute {
            if(runCatching { sessie.premium() }.getOrDefault(false)) runOnUiThread {
                if(!isDestroyed && app.site===sessie) (kaarten.getChildAt(0) as LinearLayout).apply {
                    removeAllViews()
                    addView(kop("✓ Je bent al Premium, dank je!",19f,Kleur.GOUD))
                }
            }
        }
        app.achtergrond.execute {
            val p = runCatching { app.site.shopArtikel() }.getOrNull()
            runOnUiThread {
                if (p != null && !isDestroyed) {
                    val prijs = p.optString("prijs").takeIf { it.isNotEmpty() && it != "null" }
                    uitgelicht.addView(kaart(p.optString("titel"), listOfNotNull("Uitgelicht in de shop", prijs).joinToString("\n"),
                        p.optString("url", SHOP_URL), "in de shop\nbekijken", p.optString("beeld").ifEmpty { null }),
                        LinearLayout.LayoutParams(-1,0,1f))
                    if (foto != null && Inlog(this).actief("merch"))
                        uitgelicht.addView(actieKnop("Maak een gekke foto", "merch_foto"))
                }
            }
        }
    }
}

/** A 16:9 frame with a rounded, cropped picture in it. */
fun Activity.beeld169(): Pair<Beeld169, android.widget.ImageView> {
    val k = Beeld169(this).apply { background = vlak(Kleur.TEGEL); clipToOutline = true }
    val b = android.widget.ImageView(this).apply { scaleType = android.widget.ImageView.ScaleType.CENTER_CROP }
    k.addView(b, android.widget.FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
    return k to b
}

/** One focus target per setting. The switch is only a state indicator. */
fun Activity.actieRij(titel: String, uitleg: String, actie: TextView?, aan: Boolean? = null, submenu:Boolean=true) =
    LinearLayout(this).apply {
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(18), dp(8), dp(18), dp(8))
        val hoofd = kop(titel, 16f)
        val sub = tekst(uitleg, 13f)
        addView(LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            addView(hoofd)
            addView(sub)
        }, LinearLayout.LayoutParams(0,-2,1f))
        val pijl = kop("›", 24f)
        if (aan != null) addView(android.widget.Switch(context).apply {
            isChecked = aan
            isClickable = false
            isFocusable = false
            thumbTintList = android.content.res.ColorStateList.valueOf(if (aan) Kleur.GOUD else Kleur.GRIJS)
            trackTintList = android.content.res.ColorStateList.valueOf(0xff565656.toInt())
        }) else if (actie != null && submenu) addView(pijl)
        if (actie != null) {
            isFocusable = true
            setOnClickListener { actie.performClick() }
            background = context.knopVlak()
            setOnFocusChangeListener { v, f ->
                v.background = context.knopVlak(focus = f)
                hoofd.setTextColor(if (f) Kleur.ACHTERGROND else Kleur.TEKST)
                pijl.setTextColor(hoofd.currentTextColor)
                sub.setTextColor(if (f) 0xff404040.toInt() else Kleur.GRIJS)
            }
        }
        tag = titel
    }

/** Right margin of fixed headers. The maker's own TVs show a clock in that corner, so that build keeps it free. */
val KLOK_RUIMTE = if (BuildConfig.EIGEN_BUILD) 104 else 48

/** Site buttons have a solid bottom edge, never a rounded outline or shadow. */
fun Context.knopVlak(focus: Boolean = false, premium: Boolean = false): android.graphics.drawable.LayerDrawable {
    val onder = when {
        focus -> 0xffb3960e.toInt()
        premium -> 0xffa41127.toInt()
        else -> 0xff222222.toInt()
    }
    val boven = when {
        focus -> Kleur.GOUD
        premium -> Kleur.ROOD
        else -> 0xff404040.toInt()
    }
    return android.graphics.drawable.LayerDrawable(arrayOf(vlak(onder), vlak(boven))).apply {
        setLayerInset(1, 0, 0, 0, dp(4))
    }
}

fun TextView.knopStijl(groot: Boolean = false, lijst: Boolean = false) {
    val focus = intArrayOf(if (lijst) android.R.attr.state_selected else android.R.attr.state_focused)
    val druk = intArrayOf(android.R.attr.state_pressed)
    val actief = intArrayOf(android.R.attr.state_selected)
    val normaal = intArrayOf()
    background = StateListDrawable().apply {
        addState(focus, context.knopVlak(focus = true))
        addState(druk, context.knopVlak(focus = true))
        addState(normaal, context.knopVlak())
    }
    setTextColor(android.content.res.ColorStateList(
        arrayOf(focus, druk, actief, normaal),
        intArrayOf(Kleur.ACHTERGROND, Kleur.ACHTERGROND, Kleur.GOUD, Kleur.TEKST)
    ))
    typeface = resources.getFont(R.font.leaguegothic)
    isAllCaps = true
    textSize = if (groot) 23f else 20f
    minHeight = context.dp(40)
    val zij = context.dp(if (groot) 18 else 13)
    setPadding(zij, context.dp(4), zij, context.dp(8))
}

/** Bar of the main menu: black with a thick yellow edge, so it reads as the menu without focus too. */
fun Context.menuBalk(): android.graphics.drawable.Drawable =
    android.graphics.drawable.LayerDrawable(arrayOf(vlak(Kleur.GOUD), vlak(android.graphics.Color.BLACK))).apply { setLayerInset(1, 0, 0, 0, dp(5)) }

/** An item in [menuBalk]: plain, and a yellow block with dark text while chosen. */
fun TextView.menuStijl() {
    val focus = intArrayOf(android.R.attr.state_focused)
    background = StateListDrawable().apply { addState(focus, vlak(Kleur.GOUD)); addState(intArrayOf(), vlak(0)) }
    setTextColor(android.content.res.ColorStateList(arrayOf(focus, intArrayOf()), intArrayOf(Kleur.ACHTERGROND, Kleur.TEKST)))
    textSize = 22f
    setPadding(context.dp(12), context.dp(6), context.dp(12), context.dp(9))
}

fun android.app.AlertDialog.toonInStijl() {
    show()
    window?.setBackgroundDrawable(vlak(0xff1b1b1b.toInt()))
    for (id in listOf(android.content.DialogInterface.BUTTON_POSITIVE, android.content.DialogInterface.BUTTON_NEGATIVE, android.content.DialogInterface.BUTTON_NEUTRAL)) {
        getButton(id)?.apply {
            knopStijl(groot = true)
            (layoutParams as? ViewGroup.MarginLayoutParams)?.marginStart = context.dp(6)
        }
    }
}

/** ListView gives the selected child state_selected instead of state_focused. */
fun Activity.dialoogKeuzes(labels: List<String>) =
    object : android.widget.ArrayAdapter<String>(this, android.R.layout.simple_list_item_1, labels) {
        override fun getView(position: Int, convertView: View?, parent: ViewGroup): View =
            (super.getView(position, convertView, parent) as TextView).apply {
                knopStijl(lijst = true)
            }
    }
