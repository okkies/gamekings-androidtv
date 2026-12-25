package nl.okkies.gamekings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

/** The log book and Diagnose never show a secret; normal lines stay readable. */
class MaskerTest {
    private val g = "Geh31m-waarde.met_tekens"

    @Test fun geheimenVerdwijnen() {
        listOf(
            "Authorization: Bearer $g", "authorization=Basic $g==", "bearer $g", "x-goog-api-key: $g", "api_key=$g", "apiKey\":\"$g\"",
            "https://example.com/v1?key=$g&alt=json", "sleutel=$g", "index_token: $g", "{\"token\":\"$g\"}", "client_secret=$g",
            "wachtwoord=mijn zin $g", "password: \"twee woorden $g\"", "pwd=$g&log=x", "\"password\":\"a\\\"$g\"", "wachtwoord: a,b}&$g", "0123456789abcdef0123456789abcdef:$g$g".replace(".",""), "Cookie: a=1; wordpress_logged_in_ab=$g",
            "Set-Cookie: x=$g; path=/", "wordpress_logged_in_12ab=$g", "https://cdn-eu.skiv.com/$g.mp4", "fout bij AIzaSy${"A1b2C3d4E5".repeat(3)}",
        ).forEach { regel ->
            val m = Logboek.masker(regel)
            assertFalse("$regel -> $m", g in m || "A1b2C3d4E5" in m || "mijn zin" in m || "twee woorden" in m)
        }
    }

    @Test fun gewoneRegelsBlijven() {
        listOf("actie speel item,titel,start", "in-app youtube UZqXfR_9rPM vanaf 0s", "login gelukt", "artikel geladen in 812 ms", "toets KEYCODE_DPAD_UP")
            .forEach { assertEquals(it, Logboek.masker(it)) }
    }
}
