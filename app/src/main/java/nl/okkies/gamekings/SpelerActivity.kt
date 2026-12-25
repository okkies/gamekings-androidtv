package nl.okkies.gamekings

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.Gravity
import android.view.KeyEvent
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.TextView
import android.widget.Toast
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.MediaSession
import androidx.media3.ui.PlayerView
import java.util.concurrent.Executors

/**
 * Speelt één aflevering af op de tv zelf. Premium (skiv-mp4) in ExoPlayer met een MediaSession, zodat
 * play/pause/spoelen van de afstandsbediening werken en `dumpsys media_session` laat zien dat hij speelt.
 * Gratis video's staan bij Gamekings op YouTube: die gaan naar de YouTube-app op de tv.
 *
 * Toetsen: OK = pauze/verder, links/rechts = 10 s terug/vooruit (vasthouden versnelt tot 60 s),
 * terugspoelen/vooruitspoelen = 10/30 s, omhoog/omlaag = bedieningsbalk, terug = stoppen (positie bewaard).
 */
@OptIn(UnstableApi::class)
class SpelerActivity : Activity(), Bedienbaar {

    private val werker = Executors.newSingleThreadExecutor()
    private val hoofd = Handler(Looper.getMainLooper())
    private lateinit var kijk: Kijkgeheugen
    private lateinit var view: PlayerView
    private lateinit var melding: TextView
    private var speler: ExoPlayer? = null
    private var sessie: MediaSession? = null
    private var id = 0L
    private var cdns: List<String> = emptyList()
    private var cdn = 0
    private var titel = ""
    private var bufferSinds = 0L
    private var link = ""
    private lateinit var sync: Sync

    /** Blijft hij te lang bufferen terwijl hij zou moeten spelen, dan het volgende CDN (zie Ontleden.cdnVolgorde). */
    private val vastloopWacht = object : Runnable {
        override fun run() {
            val p = speler
            if (p != null && p.playWhenReady && p.playbackState == Player.STATE_BUFFERING) {
                if (bufferSinds == 0L) bufferSinds = System.currentTimeMillis()
                else if (System.currentTimeMillis() - bufferSinds > 12_000 && volgendeCdn("buffert te lang")) bufferSinds = 0L
            } else bufferSinds = 0L
            hoofd.postDelayed(this, 2000)
        }
    }

    private val bewaarRonde = object : Runnable {
        override fun run() { bewaar(); hoofd.postDelayed(this, 5000) }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        kijk = Kijkgeheugen(this)
        sync = Sync(this)
        Uitvoer.speler = this
        id = intent.getLongExtra("id", 0L)
        link = intent.getStringExtra("link").orEmpty()
        titel = intent.getStringExtra("titel").orEmpty()
        val a = Aflevering(id, titel, intent.getStringExtra("link").orEmpty(), 0L, intent.getBooleanExtra("premium", false), null)

        view = PlayerView(this).apply {
            setBackgroundColor(Color.BLACK)
            controllerShowTimeoutMs = 3500
            setShowNextButton(false); setShowPreviousButton(false)
            keepScreenOn = true
        }
        melding = TextView(this).apply {
            textSize = 20f; setTextColor(Kleur.TEKST); gravity = Gravity.CENTER
            setPadding(dp(64), 0, dp(64), 0)
            text = "$titel\n\nLaden…"
        }
        setContentView(FrameLayout(this).apply {
            setBackgroundColor(Color.BLACK)
            addView(view, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
            addView(melding, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        })
        reacties=ReactieVak(this,view,a.id,a.link).also { it.plaats() }
        if (intent.getBooleanExtra("uitVraag",false)) {
            val undo = actieKnop("Ongedaan maken", "ongedaan")
            addContentView(undo, FrameLayout.LayoutParams(-2,-2,Gravity.TOP or Gravity.START).apply {
                leftMargin = dp(48); topMargin = dp(28)
            })
            undo.requestFocus()
            undo.postDelayed({ undo.visibility = android.view.View.GONE }, 7000)
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        val site = (application as GamekingsApp).site
        werker.execute {
            val r = runCatching { site.afspelen(a) }
            hoofd.post {
                if (isFinishing || isDestroyed) return@post
                if (site !== (application as GamekingsApp).site) { finish(); return@post }
                r.onSuccess { wat ->
                    when (wat) {
                        is Afspelen.Stream -> start(wat)
                        is Afspelen.YouTube -> { Spelers.open(this, wat.id, titel, intent.getLongExtra("start",Ontleden.hervatPositie(kijk.positie(Ontleden.vaultId(wat.id)),kijk.duur(Ontleden.vaultId(wat.id)))/1000)); finish() }
                    }
                }.onFailure { e ->
                    Log.w(LOG, "afspelen mislukt id=$id: $e")
                    if (e is LoginNodig) {
                        // Naar het inlogscherm; dat start deze aflevering zelf zodra de login klopt.
                        startActivity(Intent(this, InlogActivity::class.java).metRij(intent.wachtrij()).putAflevering(a).putExtra("melding", e.message))
                        finish(); return@post
                    }
                    melding.setTextColor(Kleur.ROOD)
                    melding.text = "$titel\n\n" + (if (e is Melding) e.message else "Gamekings is niet bereikbaar. Controleer de internetverbinding.") +
                        "\n\nDruk op terug."
                }
            }
        }
    }

    private fun start(s: Afspelen.Stream) {
        val http = DefaultHttpDataSource.Factory().setUserAgent(Site.UA).setAllowCrossProtocolRedirects(true)
        val p = ExoPlayer.Builder(this)
            .setMediaSourceFactory(DefaultMediaSourceFactory(http))
            .setSeekBackIncrementMs(10_000)
            .setSeekForwardIncrementMs(30_000)
            .build()
        speler = p
        sessie = MediaSession.Builder(this, p).setId("gamekings-$id").build()
        view.player = p
        cdns = s.urls; cdn = 0; titel = s.titel
        val duur = if (s.duurMs > 0) s.duurMs else kijk.duur(id)
        val vanaf = if(intent.hasExtra("start")) intent.getLongExtra("start",0)*1000 else Ontleden.hervatPositie(kijk.positie(id), duur)
        p.setMediaItem(item(), vanaf)
        p.addListener(object : Player.Listener {
            override fun onPlaybackStateChanged(state: Int) {
                if (state == Player.STATE_READY) melding.text = ""
                if (state == Player.STATE_ENDED) {
                    kijk.bewaar(id, p.duration.coerceAtLeast(0), p.duration.coerceAtLeast(0), sync)
                    logI("uitgekeken id=$id")
                    // After an episode: like (one tap), next, comments.
                    startActivity(Intent(this@SpelerActivity, NaAfleveringActivity::class.java).metRij(intent.wachtrij()).putExtra("item", "gk:$id")
                        .putExtra("titel", titel).putExtra("link", link).putExtra("afgelopen", true))
                    finish()
                }
            }
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                Log.i(LOG, "id=$id speelt=$isPlaying positie=${Ontleden.tijd(p.currentPosition)} cdn=${host()}")
                if (!isPlaying) bewaar()
            }
            override fun onPlayerError(error: PlaybackException) {
                Log.w(LOG, "speelfout id=$id cdn=${host()}: ${error.errorCodeName}")
                bewaar()
                if (volgendeCdn(error.errorCodeName)) return
                melding.setTextColor(Kleur.ROOD)
                melding.text = "Afspelen lukt niet (${error.errorCodeName}).\n\nDruk op terug en probeer opnieuw."
            }
        })
        p.playWhenReady = true
        p.prepare()
        Log.i(LOG, "start id=$id vanaf ${Ontleden.tijd(vanaf)} cdn=${host()}")
        if (vanaf > 0) Toast.makeText(this, "Verder vanaf ${Ontleden.tijd(vanaf)}", Toast.LENGTH_LONG).show()
        hoofd.postDelayed(bewaarRonde, 5000)
        hoofd.postDelayed(vastloopWacht, 2000)
    }

    private fun item() = MediaItem.Builder()
        .setUri(cdns[cdn])
        .setMediaId(id.toString())
        .setMediaMetadata(MediaMetadata.Builder().setTitle(titel).setArtist("Gamekings").build())
        .build()

    private fun host() = cdns.getOrNull(cdn)?.let { Uri.parse(it).host } ?: "?"

    /** Zelfde bestand van het volgende CDN, op dezelfde plek. Onwaar als er geen meer is. */
    private fun volgendeCdn(waarom: String): Boolean {
        val p = speler ?: return false
        if (cdn + 1 >= cdns.size) return false
        val positie = p.currentPosition
        cdn++
        Log.i(LOG, "id=$id wissel naar ${host()} ($waarom) op ${Ontleden.tijd(positie)}")
        p.setMediaItem(item(), positie)
        p.prepare()
        p.playWhenReady = true
        return true
    }

    private var vorigePositie = -1L
    private var eerderAf = false
    private fun bewaar() {
        val p = speler ?: return
        if (p.playbackState == Player.STATE_IDLE || p.playbackState == Player.STATE_ENDED) return
        val duur = p.duration
        if (duur <= 0) return
        val positie = p.currentPosition
        val nuAf = Ontleden.isAf(positie,duur)
        if (positie == vorigePositie && nuAf == eerderAf) return
        vorigePositie = positie
        eerderAf = nuAf
        kijk.bewaar(id,positie,duur,sync)
    }

    // ── Bedienbaar: the actions pauze/verder/spoel/… (local API and buttons alike)
    override fun status(): org.json.JSONObject {
        val p = speler
        return org.json.JSONObject().put("speelt", p?.isPlaying == true).put("item", "gk:$id").put("titel", titel)
            .put("positie_ms", p?.currentPosition ?: 0L).put("duur_ms", p?.duration?.coerceAtLeast(0) ?: 0L).put("speler", "app")
    }
    override fun pauze() { speler?.pause(); view.showController() }
    override fun verder() { speler?.play(); view.showController() }
    override fun stop() { bewaar(); finish() }
    override fun gaNaar(ms: Long) { speler?.seekTo(ms.coerceAtLeast(0)); view.showController() }

    override fun spoel(deltaMs: Long) {
        val p = speler ?: return
        val doel = (p.currentPosition + deltaMs).coerceIn(0, if (p.duration > 0) p.duration - 1000 else Long.MAX_VALUE)
        p.seekTo(doel)
        view.showController()
    }

    override fun wissel() {
        val p = speler ?: return
        if (p.isPlaying) p.pause() else p.play()
        view.showController()
    }

    fun koppel()=reacties.koppel()
    private lateinit var reacties:ReactieVak
    override fun onBackPressed() { if(!reacties.sluit()) super.onBackPressed() }
    override fun dispatchKeyEvent(e: KeyEvent): Boolean {
        reacties.toets(e)?.let { return it || super.dispatchKeyEvent(e) }
        if (currentFocus?.tag == "ongedaan") return super.dispatchKeyEvent(e)
        val p = speler ?: return super.dispatchKeyEvent(e)
        val neer = e.action == KeyEvent.ACTION_DOWN
        val balkZichtbaar = view.isControllerFullyVisible
        when (e.keyCode) {
            KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, KeyEvent.KEYCODE_SPACE -> { if (neer && e.repeatCount == 0) wissel(); return true }
            KeyEvent.KEYCODE_MEDIA_PLAY -> { if (neer) { p.play(); view.showController() }; return true }
            KeyEvent.KEYCODE_MEDIA_PAUSE -> { if (neer) { p.pause(); view.showController() }; return true }
            KeyEvent.KEYCODE_MEDIA_REWIND -> { if (neer) spoel(-Ontleden.spoelStap(e.repeatCount)); return true }
            KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> { if (neer) spoel(30_000L.coerceAtLeast(Ontleden.spoelStap(e.repeatCount))); return true }
            KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT -> if (!balkZichtbaar) {
                val stap = Ontleden.spoelStap(e.repeatCount) * Voorkeuren(this).spoelstap / 10
                if (neer) spoel(if (e.keyCode == KeyEvent.KEYCODE_DPAD_LEFT) -stap else stap)
                return true
            }
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER -> if (!balkZichtbaar) {
                if (neer && e.repeatCount == 0) wissel()
                return true
            }
        }
        return view.dispatchKeyEvent(e) || super.dispatchKeyEvent(e)
    }

    override fun onStop() {
        super.onStop()
        bewaar()
        // Weg van het scherm (terug, HOME, andere app): stoppen. De volgende keer gaat hij verder waar hij was.
        if (!isChangingConfigurations) finish()
    }

    override fun onDestroy() {
        hoofd.removeCallbacksAndMessages(null)
        bewaar()
        if (Uitvoer.speler === this) Uitvoer.speler = null
        sessie?.release(); sessie = null
        speler?.release(); speler = null
        werker.shutdownNow()
        super.onDestroy()
    }
}
