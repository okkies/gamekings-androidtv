package nl.okkies.gamekings

import android.app.Activity
import android.os.Bundle
import android.os.SystemClock
import android.util.Base64
import android.view.Gravity
import android.view.WindowManager
import android.widget.LinearLayout
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

import org.json.JSONObject
import org.json.JSONArray
import android.os.Handler
import android.os.Looper

const val WIFI="Je telefoon moet op hetzelfde wifi-netwerk zitten als de tv."

fun telefoonUrl(app:GamekingsApp,plek:String,link:String="",post:Long=0):String? {
    val api=app.startApi()
    val ip=api.eigenIp().takeIf { it.isNotBlank() } ?: run { app.stopApiZonderKoppeling(); return null }
    api.koppeling?.sluit()
    val p=SleutelPagina(app,plek,link,post)
    api.koppeling=p
    Handler(Looper.getMainLooper()).postDelayed({ p.verlaat() },181000L)   // Not scanned in time.
    Handler(Looper.getMainLooper()).postDelayed({
        if(api.koppeling===p) {
            api.koppeling=null
            p.sluit()
            app.stopApiZonderKoppeling()
        }
    },1800000L)
    return p.url(ip)
}

/** QR fragment stays on the phone. One fresh session per scan screen, unique request IVs. */
class SleutelPagina(private val app:GamekingsApp,private val plek:String,private val link:String,private val post:Long) {
    private val random=SecureRandom()
    private val geheim=ByteArray(32).also { random.nextBytes(it) }
    @Volatile private var einde=SystemClock.elapsedRealtime()+180000
    private val gezien=mutableSetOf<String>()
    @Volatile private var gekoppeld=false
    /** The QR screen closed. Nobody scanned it: the port closes too, unless an assistant is paired. */
    fun verlaat() {
        synchronized(geheim) { if(gekoppeld) return; sluit() }
        if(app.lokaleApi?.koppeling===this) { app.lokaleApi?.koppeling=null; app.stopApiZonderKoppeling() }
    }
    private var bewaard=false
    fun url(ip:String)="http://$ip:${LokaleApi.POORT}/telefoon#$plek."+Base64.encodeToString(geheim,Base64.NO_WRAP)
    fun sluit() = synchronized(geheim) { einde=0; geheim.fill(0) }
    /** The key while the page is open; never the wiped one. Own lock, so closing never waits for a request. */
    private fun sleutel():SecretKeySpec? = synchronized(geheim) { if(SystemClock.elapsedRealtime()>=einde) null else SecretKeySpec(geheim,"AES") }
    private fun koppel():Boolean = synchronized(geheim) {
        if(einde==0L) return false
        if(!gekoppeld) { gekoppeld=true; einde=SystemClock.elapsedRealtime()+1800000 }
        true
    }

    private fun fontData(id: Int) = app.resources.openRawResource(id).use { Base64.encodeToString(it.readBytes(), Base64.NO_WRAP) }
    private val league by lazy { fontData(R.font.leaguegothic) }
    private val archivo by lazy { fontData(R.font.archivonarrow) }

    @Synchronized fun antwoord(methode:String,body:String):String? {
        if(SystemClock.elapsedRealtime()>=einde) return null
        if(methode=="GET") return app.assets.open("koppelen/telefoon.html").bufferedReader().use { it.readText() }
            .replace("/*LEAGUE*/",league)
            .replace("/*ARCHIVO*/",archivo)
            .replace("/*SJCL*/",app.assets.open("koppelen/sjcl.js").bufferedReader().use { it.readText() })
            .replace("/*TAAL*/",Voorkeuren(app).taal)
        if(methode!="POST" || body.length !in 40..8192 || gezien.size>=1500) return null
        val sleutel=sleutel() ?: return null
        return runCatching {
            val b=Base64.decode(body,Base64.NO_WRAP)
            val iv=Base64.encodeToString(b,0,12,Base64.NO_WRAP)
            require(iv !in gezien)
            val cipher=Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE,sleutel,GCMParameterSpec(128,b,0,12))
            val vraag=JSONObject(String(cipher.doFinal(b,12,b.size-12),Charsets.UTF_8))
            gezien.add(iv)
            require(koppel())
            val uit=runCatching { voer(vraag) }.getOrElse { JSONObject().put("fout",true) }
            val nonce=ByteArray(12).also { random.nextBytes(it) }
            cipher.init(Cipher.ENCRYPT_MODE,sleutel,GCMParameterSpec(128,nonce))
            Base64.encodeToString(nonce+cipher.doFinal(uit.toString().toByteArray()),Base64.NO_WRAP)
        }.getOrNull()
    }

    private var vorige=""
    private var sinds=0L
    private var reacties=JSONArray()
    private fun voer(vraag:JSONObject):JSONObject {
        val op=vraag.getString("op")
        val v=Voorkeuren(app)
        val uit=JSONObject()
        when(op) {
            "status" -> {
                val status=Uitvoer.voer(app,"status")
                val a=app.activiteit()?.intent
                val id=when {
                    status.optString("item").startsWith("gk:") -> status.optString("item").removePrefix("gk:").toLongOrNull() ?: 0
                    status.optString("item").startsWith("yt:") -> a?.getLongExtra("post",0) ?: 0
                    else -> post
                }
                val adres=(if(status.has("item")) a?.getStringExtra("link") else link).orEmpty()
                if(id>0 && adres.startsWith(Site.BASIS+"/")) {
                    if(adres!=vorige || SystemClock.elapsedRealtime()-sinds>60000) {
                        reacties=runCatching { app.site.reacties(id,adres).getJSONArray("reacties") }.getOrDefault(JSONArray())
                        vorige=adres; sinds=SystemClock.elapsedRealtime()
                    }
                    uit.put("link",adres+"#comments").put("reacties",reacties)
                }
                val naam=app.indexAdres()?.tv?.takeIf { it.isNotBlank() } ?: android.provider.Settings.Global.getString(app.contentResolver,"device_name") ?: android.os.Build.MODEL
                uit.put("tv",naam.take(60).replaceFirstChar { it.uppercase() })
                uit.put("titel",status.optString("titel")).put("taal",v.taal).put("spoel",v.spoelstap)
                    .put("blip",v.blip).put("vraag",Inlog(app).actief("gemini"))
            }
            "diagnose" -> { require(plek=="diagnose"); uit.put("tekst",Diagnose.tekst(app)) }
            "account" -> {
                require(plek=="account" && !bewaard)
                app.wissel(vraag.getString("naam").trim() to vraag.getString("wachtwoord"))
                bewaard=true
            }
            "gemini","merch" -> {
                require(plek==op && !bewaard)
                val waarde=vraag.getString("waarde")
                val patroon=if(op=="gemini") "[A-Za-z0-9_-]{20,200}" else "[a-fA-F0-9]{32}:[A-Za-z0-9_-]{20,200}"
                require(waarde.matches(Regex(patroon)))
                Inlog(app).bewaar(op,waarde)
                bewaard=true
            }
            "zoeken","vraag" -> {
                val q=vraag.getString("q").trim().take(500)
                require(q.isNotBlank() && app.inBeeld())
                if(op=="zoeken") Uitvoer.voer(app,"zoek",mapOf("q" to q))
                else {
                    require(Inlog(app).actief("gemini"))
                    Handler(Looper.getMainLooper()).post {
                        app.activiteit()?.let { it.startActivity(android.content.Intent(it,VraagActivity::class.java).putExtra("q",q)) }
                    }
                }
            }
            "instellingen" -> {
                val veld=vraag.getString("veld")
                val actie=mapOf("taal" to "zet_taal","seconden" to "zet_spoelstap","aan" to "zet_blip").getValue(veld)
                Uitvoer.voer(app,actie,mapOf(veld to vraag.getString("waarde")))
            }
            else -> error("Onbekend")
        }
        if(bewaard) Handler(Looper.getMainLooper()).post { (app.activiteit() as? SleutelActivity)?.finish() }
        return uit
    }
}

class SleutelActivity:Activity() {
    private val app get()=application as GamekingsApp
    private val dienst get()=intent.getStringExtra("dienst")!!
    private var pagina:SleutelPagina?=null
    override fun onCreate(state:Bundle?) {
        super.onCreate(state)
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        val root=LinearLayout(this).apply {
            orientation=LinearLayout.VERTICAL; gravity=Gravity.CENTER; setBackgroundColor(Kleur.ACHTERGROND)
        }
        setContentView(root)
        root.addView(kop(when(dienst) { "gemini" -> "Gemini"; "merch" -> "Cloudflare Free"; "account" -> "Gamekings-account"; else -> "Gamekings op je telefoon" }))
        if(dienst in listOf("gemini","merch") && Inlog(this).sleutel(dienst)!=null) {
            root.addView(actieKnop("Sleutel wissen en uitschakelen","sleutel_wissen"))
            root.addView(actieKnop("Annuleren","terug").apply { post { requestFocus() } })
            return
        }
        val url=telefoonUrl(app,dienst,intent.getStringExtra("link").orEmpty(),intent.getStringExtra("item")?.removePrefix("gk:")?.toLongOrNull() ?: 0)
        pagina=app.lokaleApi?.koppeling
        if(url!=null) root.addView(qrBeeld(url,260)) else root.addView(tekst("Geen lokaal netwerk"))
        root.addView(tekst(WIFI))
        root.addView(tekst("Scan binnen 3 minuten. Alleen op je eigen vertrouwde wifi."))
        root.postDelayed({ if(!isDestroyed) finish() },180000)
    }
    override fun onStop() {
        pagina?.verlaat()
        super.onStop()
    }
    fun wis() { Inlog(this).bewaar(dienst,null); finish() }
}
