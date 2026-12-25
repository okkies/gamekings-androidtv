package nl.okkies.gamekings

import android.app.Activity
import android.view.*
import android.widget.*
import org.json.JSONArray
import org.json.JSONObject

fun disqus(html:String):JSONObject {
    val data=html.substringAfter("id=\"disqus-threadData\">","").substringBefore("</script>")
    val r=JSONObject(data).getJSONObject("response")
    val posts=r.optJSONArray("posts") ?: JSONArray()
    val lijst=JSONArray()
    for(i in 0 until posts.length()) {
        val p=posts.getJSONObject(i)
        if(p.optBoolean("isDeleted") || p.optBoolean("isSpam")) continue
        lijst.put(JSONObject().put("auteur",Ontleden.schoon(p.optJSONObject("author")?.optString("name") ?: "Gast"))
            .put("id",p.optString("id")).put("likes",p.optInt("likes")).put("tekst",Gegevens.tekst(p.optString("message"))))
    }
    return JSONObject().put("aantal",r.optJSONObject("thread")?.optInt("posts",lijst.length()) ?: lijst.length()).put("reacties",lijst)
}

/** A sibling of the video. The same player and session keep running when focus moves. */
class ReactieVak(private val a:Activity,private val video:View,private val post:Long,private val link:String) {
    private val app=a.application as GamekingsApp
    private val kolom=LinearLayout(a).apply { orientation=LinearLayout.VERTICAL; setPadding(a.dp(14),a.dp(18),a.dp(14),a.dp(18)) }
    private val koppelen=LinearLayout(a).apply { orientation=LinearLayout.VERTICAL }
    fun koppel() {
        val url=telefoonUrl(app,"reacties",link,post) ?: return
        a.window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        koppelen.removeAllViews()
        koppelen.addView(a.qrBeeld(url,150))
        koppelen.addView(a.tekst(WIFI,12f))
    }
    private val lijst=ScrollView(a).apply {
        setBackgroundColor(Kleur.ACHTERGROND)
        addView(kolom)
        visibility=View.GONE
    }
    fun plaats() {
        a.addContentView(lijst,FrameLayout.LayoutParams(a.dp(315),-1,Gravity.END))
    }
    fun sluit():Boolean {
        if(lijst.visibility!=View.VISIBLE) return false
        lijst.visibility=View.GONE
        a.window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        (video.layoutParams as FrameLayout.LayoutParams).also { it.marginEnd=0; video.layoutParams=it }
        video.requestFocus()
        return true
    }
    fun toets(e:KeyEvent):Boolean? {
        val open=lijst.visibility==View.VISIBLE
        val terug=e.keyCode==KeyEvent.KEYCODE_BACK && open
        if(!terug && e.keyCode!=KeyEvent.KEYCODE_DPAD_DOWN && e.keyCode!=KeyEvent.KEYCODE_CAPTIONS) return if(open) false else null
        if(open && e.keyCode==KeyEvent.KEYCODE_DPAD_DOWN) return false
        if(e.action==KeyEvent.ACTION_DOWN && e.repeatCount==0) {
            if(open) sluit() else toon()
        }
        return true
    }
    fun toon() {
        (video.layoutParams as FrameLayout.LayoutParams).also { it.marginEnd=a.dp(315); video.layoutParams=it }
        lijst.visibility=View.VISIBLE
        lijst.scrollTo(0,0)
        kolom.removeAllViews()
        kolom.addView(a.kop("Reacties",19f,Kleur.GOUD))
        val sluit=a.actieKnop("Terug naar de video","terug")
        kolom.addView(sluit)
        sluit.requestFocus()
        if(post<=0) {
            kolom.addView(a.tekst("Deze video staat alleen op YouTube. Bekijk de reacties op je telefoon."))
            kolom.addView(a.qrBeeld(link,130))
            return
        }
        kolom.addView(a.actieKnop("Reageren op je telefoon","reactie_telefoon"))
        (koppelen.parent as? ViewGroup)?.removeView(koppelen)
        koppelen.removeAllViews()
        kolom.addView(koppelen)
        val vak=LinearLayout(a).apply { orientation=LinearLayout.VERTICAL }
        kolom.addView(vak)
        vak.addView(a.tekst("Laden…"))
        app.achtergrond.execute {
            val r=runCatching { app.site.reacties(post,link).getJSONArray("reacties") }
            a.runOnUiThread {
                if(a.isDestroyed || vak.parent==null) return@runOnUiThread
                vak.removeAllViews()
                val items=r.getOrNull()
                if(items==null || items.length()==0) vak.addView(a.tekst(if(items==null) "Reacties laden lukt niet." else "Nog geen reacties."))
                else for(i in 0 until items.length()) {
                    val p=items.getJSONObject(i)
                    vak.addView(a.kop(p.optString("auteur")+"   ▲ "+p.optInt("likes"),14f,Kleur.GOUD).apply { setPadding(0,a.dp(14),0,a.dp(4)) })
                    vak.addView(a.tekst(p.optString("tekst"),14f).inhoud().apply {
                        isFocusable=true
                        setOnFocusChangeListener { _,f -> setTextColor(if(f) Kleur.TEKST else Kleur.GRIJS) }
                    })
                }
            }
        }
    }
}
