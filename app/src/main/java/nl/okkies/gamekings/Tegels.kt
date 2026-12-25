package nl.okkies.gamekings

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.text.TextUtils
import android.util.LruCache
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.concurrent.Executors

/** Gamekings-huisstijl: kleuren van gamekings.tv. */
object Kleur {
    val ACHTERGROND = Color.rgb(10, 10, 10)
    val TEGEL = Color.rgb(34, 34, 34)
    val GOUD = Color.rgb(236, 197, 16)
    val TEKST = Color.rgb(245, 245, 245)
    val GRIJS = Color.rgb(150, 150, 150)
    val ROOD = Color.rgb(199, 20, 46)
    val SPOOR = Color.rgb(60, 60, 60)
}

/** One colour per section, as on gamekings.tv (their style.css). Vault has none there; pink is our choice. */
object Accent {
    val VIDEO = Color.rgb(5, 103, 216)
    val PREMIUM = Color.rgb(199, 21, 47)
    val VAULT = Color.rgb(219, 10, 91)
    /** News, and everything without a section: search, support, settings. */
    val NIEUWS = Kleur.GOUD

    /** In a video row a Premium episode keeps the Premium colour; the other sections have one colour. */
    fun tegel(rij: Int, a: Aflevering?) = if (rij == VIDEO && a?.premium == true) PREMIUM else rij

    /** For a page that was not opened from a coloured row. */
    fun van(a: Aflevering) = when {
        a.premium -> PREMIUM
        a.ytId != null && Site.CAT_VIDEOS !in a.categorieen -> VAULT
        else -> VIDEO
    }
}

/** Ring around the focused tile. Blue, red and pink are darker than yellow on black, so they get a thin white edge. */
fun Context.focusRand(kleur: Int): android.graphics.drawable.Drawable {
    if (kleur == Kleur.GOUD) return vlak(Color.TRANSPARENT, dp(4), kleur)
    return android.graphics.drawable.LayerDrawable(arrayOf(vlak(Color.TRANSPARENT, dp(5), kleur), vlak(Color.TRANSPARENT, dp(1), Color.WHITE)))
}

/** The coloured bar in front of a heading; the text itself stays white. */
fun TextView.accentStreep(kleur: Int): TextView = apply {
    background = android.graphics.drawable.LayerDrawable(arrayOf(vlak(kleur))).apply {
        setLayerGravity(0, Gravity.START or Gravity.FILL_VERTICAL)
        setLayerWidth(0, context.dp(4))
        setLayerInset(0, 0, context.dp(2), 0, context.dp(2))
    }
    setPadding(context.dp(11), paddingTop, paddingRight, paddingBottom)
}

fun Context.dp(v: Float): Int = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, resources.displayMetrics).toInt()
fun Context.dp(v: Int): Int = dp(v.toFloat())

fun vlak(kleur: Int, rand: Int = 0, randKleur: Int = 0) = GradientDrawable().apply {
    setColor(kleur)
    if (rand > 0) setStroke(rand, randKleur)
}

/** Plaatjes van de site, verkleind tot tegelbreedte, binnen een vast budget. Alleen op de hoofdthread aanroepen. */
class Plaatjes(budgetBytes: Int = 32 * 1024 * 1024) {
    private val cache = object : LruCache<String, Bitmap>(budgetBytes) {
        override fun sizeOf(key: String, value: Bitmap) = value.allocationByteCount
    }
    private val werkers = Executors.newFixedThreadPool(3)
    private val hoofd = Handler(Looper.getMainLooper())

    fun laad(url: String?, doel: ImageView, breedte: Int) {
        doel.tag = url
        if (url == null) { doel.setImageDrawable(null); return }
        cache.get(url)?.let { doel.setImageBitmap(it); return }
        doel.setImageDrawable(null)
        if (werkers.isShutdown) return   // the screen is closing
        werkers.execute {
            if (doel.tag != url) return@execute
            val bmp = runCatching { haal(url, breedte) }.getOrNull()
            hoofd.post {
                if (werkers.isShutdown) return@post
                if (bmp != null) cache.put(url, bmp)
                if (doel.tag == url) doel.setImageBitmap(bmp)
            }
        }
    }

    private fun haal(url: String, breedte: Int): Bitmap? {
        // The public build only allows https; old posts may still carry an http picture.
        val adres = if (BuildConfig.EIGEN_BUILD) url else url.replaceFirst(Regex("^http://"), "https://")
        val c = URL(adres).openConnection() as HttpURLConnection
        c.connectTimeout = 6000; c.readTimeout = 10000
        c.setRequestProperty("User-Agent", Site.UA)
        val data = try { c.inputStream.use { it.readBytes() } } finally { c.disconnect() }
        val maat = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(data, 0, data.size, maat)
        var sample = 1
        while (maat.outWidth / (sample * 2) >= breedte) sample *= 2
        val opties = BitmapFactory.Options().apply { inSampleSize = sample; inPreferredConfig = Bitmap.Config.RGB_565 }
        val bmp = BitmapFactory.decodeByteArray(data, 0, data.size, opties) ?: return null
        if (bmp.width <= breedte * 5 / 4) return bmp
        val h = bmp.height * breedte / bmp.width
        return Bitmap.createScaledBitmap(bmp, breedte, h, true).also { if (it !== bmp) bmp.recycle() }
    }

    fun close() { werkers.shutdownNow(); cache.evictAll() }
}

/** Een vlak dat altijd 16:9 is, hoe breed de kolom ook uitvalt. */
class Beeld169(context: Context) : FrameLayout(context) {
    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val b = MeasureSpec.getSize(widthMeasureSpec)
        super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(b * 9 / 16, MeasureSpec.EXACTLY))
    }
}

class TegelHouder(val wortel: LinearLayout) : RecyclerView.ViewHolder(wortel) {
    val kader: Beeld169 = wortel.getChildAt(0) as Beeld169
    val beeld: ImageView = kader.getChildAt(0) as ImageView
    val premium: TextView = kader.getChildAt(1) as TextView
    val nieuw: View = kader.getChildAt(2)
    val balkAchter: View = kader.getChildAt(3)
    val balk: View = kader.getChildAt(4)
    val meer: TextView = kader.getChildAt(5) as TextView
    val vink: TextView = kader.getChildAt(6) as TextView
    val vasthouden: Vasthouden = kader.getChildAt(7) as Vasthouden
    val titel: TextView = wortel.getChildAt(1) as TextView
    val datum: TextView = wortel.getChildAt(2) as TextView
}

/**
 * Tegels voor een rij (vaste [breedte], één titelregel, geen datum) of voor het rooster ([breedte] null: kolombreedte,
 * twee titelregels en de datum). [programma] haalt "Programma:" voor de titel weg. [meer] = een laatste tegel
 * "Alles van …" die het rooster opent. [accent] = the section colour of the ring.
 */
class TegelAdapter(
    private val ctx: Context,
    private val plaatjes: Plaatjes,
    private val kijk: Kijkgeheugen,
    private val gekozen: (Int, Aflevering) -> Unit,
    private val bijnaAanHetEind: () -> Unit = {},
    private val breedte: Int? = null,
    private val programma: String? = null,
    private val meer: Pair<String, () -> Unit>? = null,
    private val gefocust: (Aflevering?) -> Unit = {},
    private val accent: Int = Accent.VIDEO,
) : RecyclerView.Adapter<TegelHouder>() {

    val items = ArrayList<Aflevering>()
    /** Reeks-voorvoegsel van deze rij ("EvdWL:"), bijgewerkt als de lijst verandert. */
    private var reeks: String? = null
    private fun herreken() { reeks = if (programma == null) null else Ontleden.reeksVoorvoegsel(items.map { it.titel }) }
    private val datumOpmaak = SimpleDateFormat("d MMM yyyy", Locale("nl", "NL"))
    private val rij = breedte != null

    init { setHasStableIds(true) }

    private fun isMeer(position: Int) = meer != null && position == items.size
    override fun getItemId(position: Int) = if (isMeer(position)) -1L else items[position].id
    override fun getItemCount() = items.size + if (meer != null && items.isNotEmpty()) 1 else 0
    override fun getItemViewType(position: Int) = if (isMeer(position)) 1 else 0

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): TegelHouder {
        val wortel = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            isFocusable = true
            isFocusableInTouchMode = true
            clipChildren = false; clipToPadding = false
            setPadding(ctx.dp(6), ctx.dp(6), ctx.dp(6), ctx.dp(8))
            layoutParams = RecyclerView.LayoutParams(breedte ?: ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        }
        val kader = Beeld169(ctx).apply {
            background = vlak(Kleur.TEGEL)
            clipToOutline = true
            outlineProvider = android.view.ViewOutlineProvider.BACKGROUND
        }
        kader.addView(ImageView(ctx).apply { scaleType = ImageView.ScaleType.CENTER_CROP },
            FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        kader.addView(TextView(ctx).apply {
            text = "PREMIUM"; setTextColor(Kleur.TEKST); textSize = 10f; typeface = Typeface.create(resources.getFont(R.font.archivonarrow), Typeface.BOLD)
            letterSpacing = 0.06f
            background = ctx.knopVlak(premium = true)
            setPadding(ctx.dp(5), ctx.dp(2), ctx.dp(5), ctx.dp(6))
        }, FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP or Gravity.START)
            .apply { setMargins(ctx.dp(6), ctx.dp(6), 0, 0) })
        kader.addView(View(ctx).apply {
            background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(Kleur.GOUD); setStroke(ctx.dp(2), Color.BLACK) }
            contentDescription = "nieuw"
        }, FrameLayout.LayoutParams(ctx.dp(12), ctx.dp(12), Gravity.TOP or Gravity.END).apply { setMargins(0, ctx.dp(7), ctx.dp(7), 0) })
        kader.addView(View(ctx).apply { background = vlak(Kleur.SPOOR) },
            FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ctx.dp(3), Gravity.BOTTOM).apply { setMargins(ctx.dp(7), 0, ctx.dp(7), ctx.dp(6)) })
        kader.addView(View(ctx).apply { background = vlak(Kleur.GOUD); pivotX = 0f },
            FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ctx.dp(3), Gravity.BOTTOM).apply { setMargins(ctx.dp(7), 0, ctx.dp(7), ctx.dp(6)) })
        kader.addView(TextView(ctx).apply {
            setTextColor(Kleur.TEKST); textSize = 15f; gravity = Gravity.CENTER; visibility = View.GONE
        }, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        kader.addView(TextView(ctx).apply {
            text="✓"; textSize=16f; gravity=Gravity.CENTER; setTextColor(Kleur.GOUD)
            background=vlak(Kleur.ACHTERGROND)
            contentDescription=vertaal(Voorkeuren(ctx).taal,"Bekeken"); visibility=View.GONE
        },FrameLayout.LayoutParams(ctx.dp(28),ctx.dp(28),Gravity.END or Gravity.TOP).apply { topMargin=ctx.dp(6); marginEnd=ctx.dp(6) })
        kader.addView(Vasthouden(ctx),FrameLayout.LayoutParams(-1,-1))
        wortel.addView(kader, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        wortel.addView(TextView(ctx).apply {
            setTextColor(if (rij) Kleur.GRIJS else Kleur.TEKST); textSize = if (rij) 12f else 15f
            maxLines = if (rij) 1 else 2; ellipsize = TextUtils.TruncateAt.END
            setPadding(ctx.dp(2), ctx.dp(7), ctx.dp(2), 0)
        })
        wortel.addView(TextView(ctx).apply {
            setTextColor(Kleur.GRIJS); textSize = 12f; setPadding(ctx.dp(2), ctx.dp(2), ctx.dp(2), 0)
            visibility = if (rij) View.GONE else View.VISIBLE
        })
        val h = TegelHouder(wortel)
        wortel.setOnFocusChangeListener { v, focus ->
            if(!focus) h.vasthouden.stop()
            val s = if (focus) 1.08f else 1f
            v.animate().scaleX(s).scaleY(s).setDuration(140).start()
            v.translationZ = if (focus) ctx.dp(8).toFloat() else 0f
            kader.foreground = if (focus) ctx.focusRand(Accent.tegel(accent, items.getOrNull(h.bindingAdapterPosition))) else null
            if (rij) {
                h.titel.setTextColor(if (focus) Kleur.TEKST else Kleur.GRIJS)
                h.titel.typeface = Typeface.create(ctx.resources.getFont(R.font.archivonarrow), if (focus) Typeface.BOLD else Typeface.NORMAL)
            }
            if (focus) {
                val p = h.bindingAdapterPosition
                gefocust(if (p == RecyclerView.NO_POSITION || isMeer(p)) null else items.getOrNull(p))
            }
        }
        wortel.setOnKeyListener { _,code,event ->
            val p=h.bindingAdapterPosition
            val a=items.getOrNull(p)
            if(a==null) return@setOnKeyListener false
            fun start() {
                val nu=h.bindingAdapterPosition
                if(wortel.hasFocus() && wortel.hasWindowFocus() && items.getOrNull(nu)?.id==a.id)
                    (ctx as? android.app.Activity)?.speel(a,kijk,items.drop(nu+1).take(10))
            }
            when(code) {
                android.view.KeyEvent.KEYCODE_MEDIA_PLAY -> {
                    if(event.action==0 && event.repeatCount==0) { h.vasthouden.stop(); start() }
                    true
                }
                android.view.KeyEvent.KEYCODE_DPAD_CENTER,android.view.KeyEvent.KEYCODE_ENTER,android.view.KeyEvent.KEYCODE_NUMPAD_ENTER -> {
                    h.vasthouden.toets(event,{wortel.performClick()},::start)
                    true
                }
                else -> false
            }
        }
        wortel.setOnClickListener {
            val p = h.bindingAdapterPosition
            when {
                p == RecyclerView.NO_POSITION -> {}
                isMeer(p) -> meer?.second?.invoke()
                else -> gekozen(p, items[p])
            }
        }
        if (viewType == 1) {
            kader.background = vlak(Kleur.TEGEL)
            h.beeld.visibility = View.GONE; h.premium.visibility = View.GONE; h.nieuw.visibility = View.GONE
            h.balk.visibility = View.GONE; h.balkAchter.visibility = View.GONE
            h.meer.visibility = View.VISIBLE
            h.meer.text = android.text.SpannableStringBuilder().apply {
                val b = length; append("Alles van\n"); setSpan(android.text.style.StyleSpan(Typeface.BOLD), b, length, 0)
                append((meer?.first ?: "") + "  →")
            }
        }
        return h
    }

    override fun onBindViewHolder(h: TegelHouder, position: Int, payloads: MutableList<Any>) {
        if (isMeer(position)) return
        if (payloads.isNotEmpty()) { bindKijk(h, items[position]); return }
        onBindViewHolder(h, position)
    }

    override fun onBindViewHolder(h: TegelHouder, position: Int) {
        if (isMeer(position)) return
        val a = items[position]
        h.vasthouden.stop()
        h.titel.inhoud().text = Ontleden.zonderVoorvoegsel(a.titel, programma, reeks)
        h.datum.text = if (a.gepubliceerdMs > 0) datumOpmaak.format(a.gepubliceerdMs) else ""
        h.premium.visibility = if (a.premium) View.VISIBLE else View.GONE
        plaatjes.laad(a.tegelBeeld, h.beeld, breedte ?: ctx.dp(240))
        bindKijk(h, a)
        if (position >= items.size - 8) bijnaAanHetEind()
    }

    private fun bindKijk(h: TegelHouder, a: Aflevering) {
        val klaar=kijk.af(a.id)
        h.vink.visibility=if(klaar) View.VISIBLE else View.GONE
        h.nieuw.visibility = if (!klaar && Ontleden.nieuw(a.gepubliceerdMs, System.currentTimeMillis(), kijk.geopend(a.id))) View.VISIBLE else View.GONE
        val v = Ontleden.voortgang(kijk.positie(a.id), kijk.duur(a.id))
        h.balk.scaleX = v
        val zicht = if (!klaar && v > 0f) View.VISIBLE else View.GONE
        h.balk.visibility = zicht; h.balkAchter.visibility = zicht
    }

    fun vervang(nieuw: List<Aflevering>) { items.clear(); items.addAll(nieuw); herreken(); notifyDataSetChanged() }

    fun voegToe(meer: List<Aflevering>) {
        val bekend = items.mapTo(HashSet()) { it.id }
        val echt = meer.filter { it.id !in bekend }
        if (echt.isEmpty()) return
        if (items.isEmpty()) { items.addAll(echt); herreken(); notifyDataSetChanged(); return }
        val van = items.size
        val oud = reeks
        items.addAll(echt)
        herreken()
        if (reeks != oud) notifyDataSetChanged() else notifyItemRangeInserted(van, echt.size)
    }

    fun ververs() = notifyItemRangeChanged(0, items.size, "kijk")
}

/**
 * Picture for a tile: the item's own, else for a Vault video YouTube's thumbnail. A "verder kijken" entry rebuilt
 * from the watch memory can lack the picture (Cyberpunk 2077 Phantom Liberty Preview).
 */
val Aflevering.tegelBeeld: String? get() = beeld ?: ytId?.let { "https://i.ytimg.com/vi/$it/hqdefault.jpg" }

/** One press, one result. Progress follows real time, independent of keyboard repeat rate. */
class Vasthouden(ctx:Context):View(ctx) {
    private val verf=android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
    private var begin=0L
    private var vol=0L
    private var speel:(()->Unit)?=null
    private var beweging=true
    private val gereed=Runnable {
        if(isAttachedToWindow && hasWindowFocus()) speel?.invoke()
        stop()
    }
    private val bevestig=Runnable {
        vol=android.os.SystemClock.uptimeMillis()
        invalidate()
        postDelayed(gereed,if(beweging) 120L else 0L)
    }
    fun stop() {
        removeCallbacks(bevestig); removeCallbacks(gereed)
        begin=0; vol=0; speel=null; invalidate()
    }
    override fun onDetachedFromWindow() { stop(); super.onDetachedFromWindow() }
    override fun onWindowFocusChanged(focus:Boolean) { super.onWindowFocusChanged(focus); if(!focus) stop() }
    fun toets(e:android.view.KeyEvent,kort:()->Unit,lang:()->Unit) {
        if(e.action==0 && e.repeatCount==0 && begin==0L) {
            begin=e.downTime
            beweging=android.animation.ValueAnimator.areAnimatorsEnabled()
            speel=lang
            postDelayed(bevestig,(begin+600L-android.os.SystemClock.uptimeMillis()).coerceAtLeast(0))
            invalidate()
        } else if(e.action==1 && begin!=0L && vol==0L) {
            val duur=e.eventTime-begin
            if(!e.isCanceled && duur>=600) { removeCallbacks(bevestig); bevestig.run(); return }
            stop()
            if(!e.isCanceled && duur<300L) kort()
        }
    }
    override fun onDraw(c:android.graphics.Canvas) {
        if(begin==0L) return
        val nu=android.os.SystemClock.uptimeMillis()
        val x=width/2f; val y=height/2f
        val fractie=((nu-begin)/600f).coerceIn(0f,1f)
        verf.color=Kleur.GOUD; verf.alpha=210
        if(beweging) c.drawCircle(x,y,kotlin.math.hypot(x,y)*fractie,verf)
        else c.drawRect(0f,height-ctxDp(),width*fractie,height.toFloat(),verf)
        val puls=if(vol>0 && beweging) kotlin.math.sin(Math.PI*((nu-vol)/120.0).coerceIn(0.0,1.0)).toFloat() else 0f
        val r=y*(.23f+.05f*puls)
        verf.color=if(beweging && fractie>.17f) Kleur.ACHTERGROND else Kleur.GOUD
        c.drawPath(android.graphics.Path().apply { moveTo(x-r*.7f,y-r); lineTo(x+r,y); lineTo(x-r*.7f,y+r); close() },verf)
        postInvalidateOnAnimation()
    }
    private fun ctxDp()=context.dp(5).toFloat()
}
