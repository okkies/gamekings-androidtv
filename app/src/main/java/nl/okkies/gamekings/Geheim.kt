package nl.okkies.gamekings

import android.app.Activity
import android.view.KeyEvent
import android.view.Window

/**
 * Own build only: the Konami code (↑↑↓↓←→←→) on every screen of the app (0.2.0.4). Each activity's
 * window callback is wrapped once; keys pass through unchanged. One [Konami] for the whole app, so moving between
 * screens does not reset it. Almost there (the first four right) but not complete: the keys are logged.
 */
object Geheim {
    private val konami = Konami()
    private val recent = ArrayDeque<Int>()
    @Volatile var gevonden = false

    fun luister(a: Activity) {
        val w = a.window ?: return
        val oud = w.callback ?: return
        if (oud is Omhulsel) return
        w.callback = Omhulsel(oud, a)
    }

    private class Omhulsel(val oud: Window.Callback, val a: Activity) : Window.Callback by oud {
        override fun dispatchKeyEvent(e: KeyEvent): Boolean {
            if (e.action == KeyEvent.ACTION_DOWN && e.repeatCount == 0) druk(a, e.keyCode, e.eventTime)
            return oud.dispatchKeyEvent(e)
        }
    }

    private var uitgesteld = false
    fun toonUitgesteld(a: HoofdActivity) {
        if (!uitgesteld) return
        uitgesteld = false
        toon(a)
    }

    private fun toon(a: Activity) {
        a.startActivity(Paneel.intent(a, "Often imitated, never duplicated.", listOf("Je vond de geheime rij: Brievenmaandag staat nu onderaan het startscherm."), null))
    }

    private fun druk(a: Activity, toets: Int, ms: Long) {
        recent.addLast(toets); while (recent.size > 8) recent.removeFirst()
        if (konami.druk(toets, ms)) {
            gevonden = true; recent.clear()
            logI("konami herkend (${a.javaClass.simpleName})")
            if (a is Bedienbaar) uitgesteld = true else toon(a)
        } else if (recent.size == 8 && recent.take(4) == listOf(19, 19, 20, 20)) {
            logI("konami bijna: ${recent.joinToString(",")} (${a.javaClass.simpleName})")
        }
    }
}
