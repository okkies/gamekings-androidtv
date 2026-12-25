package nl.okkies.gamekings

import android.app.Activity
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast

/**
 * One-time YouTube sign-in via Google OAuth Device Flow on the optional index service.
 * No OAuth client credentials or tokens ever touch the app: the index starts and polls the flow,
 * and this screen only renders the verification URL (as QR) and user code.
 */
class YoutubeLoginActivity : Activity() {
    private val app get() = application as GamekingsApp
    private val hoofd = Handler(Looper.getMainLooper())
    private lateinit var urlTekst: TextView
    private lateinit var codeTekst: TextView
    private lateinit var statusTekst: TextView
    private lateinit var qrVak: FrameLayout
    private lateinit var opnieuwKnop: TextView
    private var intervalMs = 5000L
    private var pollt = false

    private val pollTaak = object : Runnable {
        override fun run() {
            if (!pollt || isFinishing || isDestroyed) return
            app.achtergrond.execute {
                val res = runCatching { app.index.youtubeLoginPoll() }
                runOnUiThread {
                    if (!pollt || isFinishing || isDestroyed) return@runOnUiThread
                    res.onSuccess { o ->
                        when (o.optString("staat")) {
                            "gekoppeld" -> {
                                pollt = false
                                Toast.makeText(this@YoutubeLoginActivity, "YouTube connected", Toast.LENGTH_SHORT).show()
                                setResult(RESULT_OK)
                                finish()
                            }
                            "verlopen" -> {
                                pollt = false
                                toonVerlopen()
                            }
                            else -> {
                                val iv = o.optLong("interval_s", 5L).coerceIn(2L, 30L)
                                intervalMs = iv * 1000L
                                hoofd.postDelayed(this, intervalMs)
                            }
                        }
                    }.onFailure {
                        hoofd.postDelayed(this, intervalMs)
                    }
                }
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (!BuildConfig.EIGEN_BUILD) { finish(); return }
        val wortel = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(Kleur.ACHTERGROND)
            setPadding(dp(56), dp(36), dp(56), dp(36))
        }
        val links = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        links.addView(woordmerk(), LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(20)).apply { bottomMargin = dp(24) })
        links.addView(kop("Sign in to YouTube", 28f))
        links.addView(tekst("Scan the QR code or open the link on your phone, then enter this code.", 15f)
            .apply { setPadding(0, dp(8), 0, dp(16)) })

        urlTekst = tekst("", 18f, Kleur.TEKST).inhoud().apply { setPadding(0, 0, 0, dp(14)) }
        links.addView(urlTekst)

        codeTekst = TextView(this).apply {
            text = "…"
            textSize = 42f
            typeface = resources.getFont(R.font.leaguegothic)
            setTextColor(Kleur.GOUD)
            gravity = Gravity.CENTER
            background = vlak(Kleur.TEGEL, dp(2), Kleur.GOUD)
            setPadding(dp(28), dp(14), dp(28), dp(14))
        }.inhoud()
        links.addView(codeTekst, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            .apply { bottomMargin = dp(18) })

        statusTekst = tekst("Waiting for sign-in…", 15f)
        links.addView(statusTekst, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            .apply { bottomMargin = dp(20) })

        val knoppen = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        opnieuwKnop = actieKnop("Try again", "youtube_login_opnieuw", groot = true).apply { visibility = View.GONE }
        knoppen.addView(opnieuwKnop, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            .apply { marginEnd = dp(12) })
        val sluit = actieKnop("Close", "terug", groot = true)
        knoppen.addView(sluit)
        links.addView(knoppen)

        wortel.addView(links, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        qrVak = FrameLayout(this).apply { setPadding(dp(32), 0, 0, 0) }
        wortel.addView(qrVak, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        setContentView(wortel)
        sluit.requestFocus()
        startCode()
    }

    fun startCode() {
        pollt = false
        hoofd.removeCallbacks(pollTaak)
        opnieuwKnop.visibility = View.GONE
        statusTekst.text = "Waiting for sign-in…"
        codeTekst.text = "…"
        qrVak.removeAllViews()
        app.achtergrond.execute {
            val res = runCatching { app.index.youtubeLoginStart() }
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                res.onSuccess { o ->
                    val url = o.optString("verification_url").ifEmpty { "https://www.google.com/device" }
                    val code = o.optString("user_code")
                    if (code.isEmpty()) {
                        toonMislukt()
                        return@runOnUiThread
                    }
                    urlTekst.text = url
                    codeTekst.text = code
                    qrVak.removeAllViews()
                    qrVak.addView(qrBeeld(url, 250))
                    intervalMs = o.optLong("interval_s", 5L).coerceIn(2L, 30L) * 1000L
                    pollt = true
                    hoofd.postDelayed(pollTaak, intervalMs)
                }.onFailure {
                    toonMislukt()
                }
            }
        }
    }

    private fun toonVerlopen() {
        statusTekst.text = "Code expired. Press Try again."
        opnieuwKnop.visibility = View.VISIBLE
        opnieuwKnop.requestFocus()
    }

    private fun toonMislukt() {
        statusTekst.text = "Could not start sign-in. Press Try again."
        opnieuwKnop.visibility = View.VISIBLE
        opnieuwKnop.requestFocus()
    }

    override fun onDestroy() {
        pollt = false
        hoofd.removeCallbacksAndMessages(null)
        super.onDestroy()
    }
}
