package nl.okkies.gamekings

import android.app.Activity
import android.os.Bundle
import android.view.View
import android.widget.*
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** Compact records keyed by episode only. No person or subject index. */
object Gegevens {
    fun isAflevering(cats:List<Int>) = Site.CAT_VIDEOS in cats || Site.CAT_PREMIUM in cats
    @Volatile private var pakket:JSONObject?=null
    private fun basis(app:GamekingsApp)=pakket ?: synchronized(this) {
        pakket ?: app.assets.open("afleveringen.json").bufferedReader().use { JSONObject(it.readText()) }.also { pakket=it }
    }
    fun aanvullen(app:GamekingsApp,lijst:List<Aflevering>) {
        val data=basis(app)
        val laatste=data.keys().asSequence().mapNotNull { it.toLongOrNull() }.maxOrNull() ?: return
        val map=File(app.filesDir,"afleveringen033")
        lijst.filter { it.id>laatste && !data.has(it.id.toString()) && !File(map,it.id.toString()).exists() }
            .take(3).forEach { a -> runCatching { bestand(app,a,tekst(app.site.artikel(a.link).second)) } }
    }
    private val gasten = Regex("""(?i)\b(?:schuiven|schuift|zitten|zit|met|gast)\s+([^.!?;:\n]{2,90}?)\s+aan\b|\b([^.!?;:\n]{2,60}?)\s+heeft gezelschap van\s+([^.!?;:\n]{2,60})|\bgast\s+([^.!?;:\n]{2,50}?) aan bij ([^.!?;:\n]{2,50})""")
    private val persoon = Regex("""\b(?:JJ|Jelle|Koos|Boris|Huey|Jasper|Shelly|Daan|Skate|Steven|Sjaak|Falco|Dennis|Kees|David|Emiel|Jelle|Pascal|Martin|Kevin|Jan|Simon|Jeffrey|Roy|Melle|Jordy)\b""")
    private val tijd = Regex("""(?m)^\s*(?:[-•]\s*)?(?:(\d{1,2}):)?(\d{1,3}):([0-5]\d)\s*[-–—|:]?\s*([^\n]{1,120}?)(?=\s+\d{1,3}:\d{2}|$)""")
    fun tekst(html:String) = Ontleden.schoon(html.replace(Regex("(?is)<(script|style).*?</\\1>"),"")
        .replace(Regex("(?i)<(?:br\\s*/?|/p|/h[1-6]|/li)>"),"\n").replace(Regex("<[^>]+>"),""))
    fun maak(titel:String, tekst:String):JSONObject {
        val namen = linkedSetOf<String>()
        val hoofdstukken = JSONArray()
        gasten.findAll(tekst).forEach { m ->
            m.groupValues.drop(1).forEach { groep ->
                groep.split(Regex(",| en | & ")).forEach { deel ->
                    val naam = persoon.find(deel)?.value ?: deel.trim().takeIf {
                        it.matches(Regex("""[\p{Lu}][\p{L}'-]{1,22}(?: (?:van |de )?[\p{Lu}][\p{L}'-]{1,22})?"""))
                    }
                    if(naam!=null) namen.add(naam)
                }
            }
        }
        Regex("""\baan bij ([\p{Lu}][\p{L}'-]+)""").findAll(tekst).forEach { namen.add(it.groupValues[1]) }
        tijd.findAll(tekst).forEach { m ->
            val (uur,min,sec,kop)=m.destructured
            if(kop.trim().startsWith("uur",true)) return@forEach
            val start=(uur.toIntOrNull() ?: 0)*3600+min.toInt()*60+sec.toInt()
            hoofdstukken.put(JSONArray().put(start).put(kop.trim()))
        }
        return JSONObject().put("wie",JSONArray(namen)).put("hoofdstukken",hoofdstukken)
    }
    fun bestand(app:GamekingsApp,a:Aflevering,tekst:String):JSONObject {
        val map = File(app.filesDir,"afleveringen033").apply { mkdirs() }
        val f = File(map,a.id.toString())
        val bron = runCatching { basis(app).optJSONObject(a.id.toString()) }.getOrNull()
        if(bron!=null) {
            if(tekst.isBlank()) return bron
            val vers=maak(a.titel,tekst)
            for(k in listOf("wie","hoofdstukken")) if(vers.getJSONArray(k).length()==0) vers.put(k,bron.optJSONArray(k))
            return vers
        }
        if(f.exists()) runCatching { return JSONObject(f.readText()) }
        return maak(a.titel,tekst).put("titel",a.titel).put("datum",a.gepubliceerdMs).put("programma",JSONArray(a.categorieen)).also { gegevens ->
            if(tekst.isNotBlank()) runCatching { f.writeText(gegevens.toString()) }
        }
    }
}

class AfleveringPagina : Activity() {
    private var vorige:Aflevering?=null
    private var volgende:Aflevering?=null
    private lateinit var gezien:TextView
    private lateinit var bewaar:TextView
    private val app get()=application as GamekingsApp
    private val kijk by lazy { Kijkgeheugen(this) }
    private var bezig=false
    private fun labels(a:Aflevering) {
        gezien.text=vertaal(Voorkeuren(this).taal,if(kijk.af(a.id)) "Markeer als niet bekeken" else "Markeer als bekeken")
        bewaar.text=vertaal(Voorkeuren(this).taal,if(kijk.later(a.id)) "Uit Later kijken" else "Later kijken")
    }
    private fun programma(a:Aflevering)=a.categorieen.firstOrNull { it !in Ontleden.GEEN_PROGRAMMA }
    fun kies(keuze:String) {
        val a=intent.aflevering() ?: return
        when(keuze) {
            "bekeken" -> {
                kijk.markeerGeopend(a)
                kijk.markeer(a.id,!kijk.af(a.id),Sync(this))
                labels(a)
                laatst=kijk.tijdstip(a.id)
                if(hervatten!=null) recreate()
            }
            "later" -> { kijk.bewaarLater(a); labels(a) }
            "vorige","volgende" -> {
                val b=if(keuze=="vorige") vorige else volgende
                if(b!=null) tegelGekozen(listOf(b),b)
            }
            "eerder" -> {
                val cat=programma(a) ?: return
                if(bezig || vorige==null) return
                val taal=Voorkeuren(this).taal
                android.app.AlertDialog.Builder(this)
                    .setTitle(vertaal(taal,"Alles hiervóór als bekeken"))
                    .setMessage(vertaal(taal,"Alle oudere afleveringen van dit programma markeren?"))
                    .setNegativeButton(android.R.string.cancel,null)
                    .setPositiveButton(android.R.string.ok) { _,_ -> markeerOuder(a,cat) }.create().toonInStijl()
            }
        }
    }
    private fun markeerOuder(a:Aflevering,cat:Int) {
        bezig=true
        val sync=Sync(this)
        app.achtergrond.execute {
            val resultaat=runCatching {
                val ids=linkedSetOf<Long>()
                var pagina=1
                do {
                    val deel=app.site.afleveringen(cat,pagina,null,100,a.gepubliceerdMs)
                    deel.items.filter { it.gepubliceerdMs in 1L until a.gepubliceerdMs && !kijk.af(it.id) }.forEach { ids.add(it.id) }
                    pagina++
                } while(pagina<=deel.totaalPaginas)
                ids.forEach { kijk.markeer(it,true,sync) }
                "Bijgewerkt"
            }.getOrDefault("Bijwerken mislukt")
            runOnUiThread {
                bezig=false
                if(!isDestroyed) Toast.makeText(this,vertaal(Voorkeuren(this).taal,resultaat),Toast.LENGTH_SHORT).show()
            }
        }
    }
    private var ytLikeKnop:TextView?=null
    private val ytStand=LikeStand()
    private fun werkLikeKnopBij() {
        val k=ytLikeKnop ?: return
        k.text=if(ytStand.geliket) "✓ Liked" else "Like"
        k.isSelected=ytStand.geliket
    }
    private fun laadYoutubeLike(yt:String) {
        if(!BuildConfig.EIGEN_BUILD || !app.index.ingesteld()) return
        val nr=ytStand.vraag()
        app.achtergrond.execute {
            val res=runCatching { app.index.youtubeLikeStatus(yt) }
            runOnUiThread {
                if(isDestroyed || isFinishing) return@runOnUiThread
                res.onSuccess { o ->
                    if(ytStand.status(nr,o.optBoolean("gekoppeld",false),o.optBoolean("geliket",false))) werkLikeKnopBij()
                }
            }
        }
    }
    fun toggleYoutubeLike() {
        if(!BuildConfig.EIGEN_BUILD) return
        val yt=intent.aflevering()?.ytId ?: return
        if(!app.index.ingesteld()) {
            Toast.makeText(this,"Index not configured",Toast.LENGTH_SHORT).show()
            return
        }
        // The index decides whether sign-in is needed (401). The local state may still be loading or
        // have failed, and then a linked viewer must not land on the sign-in screen.
        val doel=ytStand.druk() ?: return
        app.achtergrond.execute {
            val res=runCatching { app.index.youtubeLikeZet(yt,doel) }
            runOnUiThread {
                val opnieuw=res.getOrNull()?.second?.optString("fout")=="opnieuw_koppelen"
                ytStand.klaar(res.getOrNull()?.let { (code,o) -> if(code==200) o.optBoolean("geliket",doel) else if(opnieuw) false else null })
                if(isDestroyed || isFinishing) return@runOnUiThread
                werkLikeKnopBij()
                res.onSuccess { (code,_) ->
                    if(opnieuw) {
                        startActivity(android.content.Intent(this,YoutubeLoginActivity::class.java))
                    } else if(code!=200) {
                        Toast.makeText(this,"Could not update like",Toast.LENGTH_SHORT).show()
                    }
                }.onFailure {
                    Toast.makeText(this,"Could not update like",Toast.LENGTH_SHORT).show()
                }
            }
        }
    }
    private var laatst:Long?=null
    override fun onResume() {
        super.onResume()
        val a=intent.aflevering() ?: return
        val tijd=kijk.tijdstip(a.id)
        if(laatst!=null && laatst!=tijd) recreate()
        laatst=tijd
        a.ytId?.let { laadYoutubeLike(it) }
    }
    private var hervatten:TextView?=null
    private var sponsorTekst:View?=null
    fun sponsor() { sponsorTekst?.apply { visibility=if(visibility==View.GONE) View.VISIBLE else View.GONE } }
    private val beelden=Plaatjes()
    override fun onDestroy() { beelden.close(); super.onDestroy() }
    override fun onCreate(state:Bundle?) {
        super.onCreate(state)
        val a = intent.aflevering() ?: return finish()
        val vak=LinearLayout(this).apply {
            orientation=LinearLayout.VERTICAL
            setPadding(dp(42),0,dp(42),dp(36))
        }
        setContentView(ScrollView(this).apply {
            setBackgroundColor(Kleur.ACHTERGROND)
            setPadding(0, dp(64), 0, 0)
            clipToPadding = true
            addView(vak)
        })
        val boven = LinearLayout(this)
        val beeld = ImageView(this).apply { scaleType = ImageView.ScaleType.CENTER_CROP }
        boven.addView(beeld,LinearLayout.LayoutParams(dp(320),dp(180)))
        a.beeld?.let { beelden.laad(it,beeld,dp(360)) }
        val rechts = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(22),0,0,0) }
        boven.addView(rechts,LinearLayout.LayoutParams(0,-2,1f))
        rechts.addView(kop(a.titel,21f).inhoud().accentStreep(intent.getIntExtra("accent",Accent.van(a))))
        if(a.gepubliceerdMs>0) rechts.addView(tekst(java.text.SimpleDateFormat("d MMMM yyyy",java.util.Locale("nl")).format(java.util.Date(a.gepubliceerdMs))))
        fun knoppen() = LinearLayout(this).apply {
            setPadding(0,dp(9),0,0)
            dividerDrawable=android.graphics.drawable.GradientDrawable().apply { setSize(dp(8),dp(1)); setColor(android.graphics.Color.TRANSPARENT) }
            showDividers=LinearLayout.SHOW_DIVIDER_MIDDLE
        }
        val acties=knoppen()
        rechts.addView(HorizontalScrollView(this).apply { addView(acties) })
        vak.addView(boven)
        fun speelKnop(label:String,sec:Int?) = actieKnop(label,"speel",{ buildMap {
            put("item",a.sleutel); put("titel",a.titel); if(sec!=null) put("start",sec.toString())
        } })
        val start=if(kijk.af(a.id)) 0 else Ontleden.hervatPositie(kijk.positie(a.id),kijk.duur(a.id))
        if(start>0) {
            hervatten=speelKnop("Verder kijken vanaf "+Ontleden.tijd(start),null)
            acties.addView(hervatten)
        }
        acties.addView(speelKnop(if(start>0) "Opnieuw vanaf begin" else "Afspelen",0))
        if(a.id>0) acties.addView(actieKnop("Reacties","reacties_tonen",{mapOf("item" to a.sleutel)}))
        if(BuildConfig.EIGEN_BUILD && a.ytId!=null) {
            val likeKnop=actieKnop("Like","youtube_like",{mapOf("video" to a.ytId)})
            ytLikeKnop=likeKnop
            werkLikeKnopBij()
            acties.addView(likeKnop)
        }
        acties.getChildAt(0).requestFocus()
        fun keuze(label:String,waarde:String)=actieKnop(label,"aflevering_keuze",{mapOf("keuze" to waarde)})
        val extra=knoppen()
        gezien=keuze("Markeer als bekeken","bekeken")
        bewaar=keuze("Later kijken","later")
        labels(a)
        extra.addView(gezien); extra.addView(bewaar)
        rechts.addView(HorizontalScrollView(this).apply { addView(extra) })
        val buren=knoppen()
        vak.addView(HorizontalScrollView(this).apply { addView(buren) })
        val cat=programma(a)
        if(cat!=null && a.gepubliceerdMs>0) app.achtergrond.execute {
            fun buur(ouder:Boolean)=runCatching {
                app.site.afleveringen(cat,1,null,3,a.gepubliceerdMs,ouder).items.firstOrNull { it.id!=a.id && (if(ouder) it.gepubliceerdMs<a.gepubliceerdMs else it.gepubliceerdMs>a.gepubliceerdMs) }
            }.getOrNull()
            val voor=buur(true)
            val na=buur(false)
            runOnUiThread {
                if(isDestroyed || isFinishing) return@runOnUiThread
                vorige=voor; volgende=na
                if(voor!=null) buren.addView(keuze("Vorige aflevering","vorige"))
                if(na!=null) buren.addView(keuze("Volgende aflevering","volgende"))
                if(voor!=null) buren.addView(keuze("Alles hiervóór als bekeken","eerder"))
            }
        }
        val inhoud=tekst(a.samenvatting,15f).inhoud().apply { setPadding(0,dp(10),0,0) }
        if(a.id<0) { vak.addView(inhoud); return }
        app.achtergrond.execute {
            val t=runCatching { Gegevens.tekst(app.site.artikel(a.link).second) }.getOrDefault("")
            val meta=Gegevens.bestand(app,a,t)
            runOnUiThread {
                if(isDestroyed || isFinishing) return@runOnUiThread
                val (sponsor,rest)=t.lines().partition { it.contains("mede mogelijk gemaakt door",true) }
                // In view without a press, above the long text; the button still folds it away.
                if(sponsor.isNotEmpty()) {
                    val uitleg=tekst(sponsor.joinToString("\n").trim(),14f,Kleur.TEKST).inhoud()
                    sponsorTekst=uitleg
                    val regel=knoppen().apply { gravity=android.view.Gravity.CENTER_VERTICAL }
                    regel.addView(actieKnop("Sponsor","sponsor_tonen"))
                    regel.addView(uitleg,LinearLayout.LayoutParams(0,-2,1f))
                    vak.addView(regel)
                }
                for(veld in listOf("wie")) {
                    val waarden=meta.optJSONArray(veld) ?: continue
                    if(waarden.length()==0) continue
                    val groep=knoppen()
                    groep.addView(kop( "Wie zit erin?   ",14f))
                    for(i in 0 until waarden.length()) {
                        val q=waarden.getString(i)
                        groep.addView(actieKnop(q,"zoek",{mapOf("q" to q)}))
                    }
                    vak.addView(HorizontalScrollView(this).apply { addView(groep) })
                }
                val tijden=meta.optJSONArray("hoofdstukken") ?: JSONArray()
                for(i in 0 until tijden.length()) {
                    val deel=tijden.getJSONArray(i)
                    vak.addView(speelKnop(Ontleden.tijd(deel.getLong(0)*1000)+"  "+deel.getString(1),deel.getInt(0)))
                }
                if(t.isNotEmpty()) inhoud.text=rest.joinToString("\n").trim()
                inhoud.isFocusable=true
                vak.addView(inhoud)
            }
        }
    }
}
