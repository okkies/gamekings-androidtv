package nl.okkies.gamekings

import org.junit.Assert.*
import org.junit.Test
import java.io.File

/** Every Dutch UI text in the sources has an English and Japanese version; content is never touched. */
class TaalTest {
    private val plek = Regex("""\{\d\*?\}""")

    @Test fun tabelIsVolledig() {
        val gezien = HashSet<String>()
        for ((nl, en, ja) in Taal.TABEL) {
            assertTrue("dubbel in de tabel: $nl", gezien.add(nl))
            assertTrue("leeg: $nl", en.isNotBlank() && ja.isNotBlank())
            val p = plek.findAll(nl).map { it.value }.sorted().toList()
            assertEquals("plekken en: $nl", p, plek.findAll(en).map { it.value }.sorted().toList())
            assertEquals("plekken ja: $nl", p, plek.findAll(ja).map { it.value }.sorted().toList())
        }
    }

    @Test fun vasteTekst() {
        assertEquals("Settings", vertaal("en", "Instellingen"))
        assertEquals("設定", vertaal("ja", "Instellingen"))
        assertEquals("Instellingen", vertaal("nl", "Instellingen"))
        assertEquals("Instellingen", vertaal("fr", "Instellingen"))
        assertEquals("Continue watching", vertaal("en-GB", "Verder kijken"))
        assertEquals("  Vault", vertaal("ja", "  Vault"))
        assertEquals("  Search", vertaal("en", "  Zoeken"))
        assertEquals("PREMIUM", vertaal("en", "PREMIUM"))
    }

    @Test fun dynamischeTekst() {
        assertEquals("Next (7)", vertaal("en", "Volgende (7)"))
        assertEquals("次へ (7)", vertaal("ja", "Volgende (7)"))
        assertEquals("Comments  ·  12", vertaal("en", "Reacties  ·  12"))
        assertEquals("「Zelda」の検索結果（サイトとVault）", vertaal("ja", "Zoekresultaten voor \"Zelda\" (site en Vault)"))
        assertEquals("Search results for \"Zelda\" (site and Vault)  ·  no login yet (Account)",
            vertaal("en", "Zoekresultaten voor \"Zelda\" (site en Vault)  ·  nog geen login (Account)"))
        assertEquals("Couldn't load comments: Can't reach Gamekings.", vertaal("en", "Reacties niet te laden: Gamekings is niet bereikbaar."))
        assertEquals("Couldn't fetch any news. ", vertaal("en", "Geen nieuws te halen. "))
        assertEquals("You were at 12:04. ▶ resumes.", vertaal("en", "Je was op 12:04. ▶ speelt verder."))
        assertEquals("Continue at 12:04 (tv B). ▶ resumes.", vertaal("en", "Verder bij 12:04 (tv B). ▶ speelt verder."))
        assertEquals("31 min left  ·  new", vertaal("en", "nog 31 min  ·  nieuw"))
        assertEquals("Skip step left/right · 30", vertaal("en", "Spoelstap links/rechts · 30"))
        assertEquals("GK Daily: Pilot\n\nLoading…", vertaal("en", "GK Daily: Pilot\n\nLaden…"))
        assertEquals("Pilot\n\nこのページに動画が見つかりません。\n\n戻るを押してください。",
            vertaal("ja", "Pilot\n\nGeen video gevonden op deze pagina.\n\nDruk op terug."))
        assertEquals("Available 0.3.2 · 0.3.1 · checked 20-12 16:00", vertaal("en", "Beschikbaar 0.3.2 · 0.3.1 · gecheckt 20-12 16:00"))
        assertEquals("✓ Yellow (2017)", vertaal("en", "✓ Geel (2017)"))
        assertEquals("✓ Current logo (2017–now)", vertaal("en", "✓ Huidig logo (2017–nu)"))
        assertEquals("✓ 現在のロゴ (2017–現在)", vertaal("ja", "✓ Huidig logo (2017–nu)"))
        assertEquals("All of\nGK Daily  →", vertaal("en", "Alles van\nGK Daily  →"))
        assertTrue(vertaal("en", "Gemaakt door een kijker, niet door of namens Gamekings. Naam en logo zijn van Gamekings.\n$DISCLAIMER_NL\n\n" +
            "Broncode en licentie: zie de README van het project.").contains("No money, commission or affiliate"))
    }

    @Test fun datums() {
        assertEquals("today 11:32", vertaal("en", "vandaag 11:32"))
        assertEquals("昨日 18:05", vertaal("ja", "gisteren 18:05"))
        assertEquals("Sat 12 Dec 09:15", vertaal("en", "za 12 dec 09:15"))
        assertEquals("2024年12月12日(木) 09:15", vertaal("ja", "do 12 dec 2024 09:15"))
        assertEquals("3 May 2026", vertaal("en", "3 mei 2026"))
        assertEquals("2026年3月3日", vertaal("ja", "3 mrt. 2026"))
        assertEquals("12 Dec", vertaal("en", "12 dec."))
        assertEquals("The last change wins, including Mark unwatched", vertaal("en", "De laatste wijziging telt, ook bij Niet bekeken"))
    }

    @Test fun inhoudBlijftStaan() {
        for (s in listOf("GK Daily: Vier no-shows", "Einde van de week", "Brievenmaandag", "Danny", "GTA 6: alles wat we weten",
                "Wat een topaflevering weer!", "•  Snellere start")) {
            assertEquals(s, vertaal("en", s))
        }
        assertEquals("Brievenmaandag", vertaal("ja", "Brievenmaandag"))
    }

    @Test fun hulpIsVertaald() {
        for (s in HULP.flatMap { (groep, regels) -> listOf(groep) + regels.flatMap { listOf(it.first, it.second) } })
            if (s.any { it.isLetter() } && s != "OK") assertTrue(s, Taal.bekend(s))
    }

    @Test fun hulpjes() {
        assertEquals(listOf("nl", "en", "ja"), Taal.TALEN)
        assertEquals("日本語", Taal.NAMEN["ja"])
        assertEquals("ja-JP", Taal.spraak("ja"))
        assertEquals("nl-NL", Taal.spraak("xx"))
        assertEquals("1,5", String.format(Taal.locale("nl"), "%.1f", 1.5))
        assertEquals("1.5", String.format(Taal.locale("en"), "%.1f", 1.5))
    }

    // ── coverage: scan the sources for Dutch UI literals

    /** Literals that are not UI (technical values, API texts for the assistant, log/diagnose lines, the AI prompt). */
    private val technisch = setOf(
        "UCJNHDVwzwloz_ljUO5WJfEw", "UCOy1SAoOFMqd9zrNFYwIk9Q", // YouTube channel IDs in Site.feed, not displayed
        "Content-Type", "POST", "GET", "UTF-8", "Gamekings", "Gk", "OK", "Error", "200 OK", "410 Gone",
        "Mozilla/5.0 (Linux; Android 11; TV) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/127.0 Safari/537.36",
        "Keep the exact product, colours and print from image 0. A tiny retro arcade on the moon, two excited cartoon penguins " +
            "unveiling this oversized product as a trophy, confetti, playful studio lighting.",
        "Content-Disposition: form-data; name=\"⟨⟩\"", "Content-Disposition: form-data; name=\"input_image_0\"; filename=\"product.jpg\"",
        "Content-Type: image/jpeg", "Bearer ", "Authorization", "User-Agent", "Accept-Language", "Referer", "X-WP-TotalPages",
        "Location", "SHA-256", "AES", "AES/GCM/NoPadding", "SetJavaScriptEnabled", "DEPRECATION", "Deprecated in Java",
        "HTTP/1.1 ", "HTTP/1.1 ⟨⟩ ⟨⟩\r\nContent-Type: application/json; charset=utf-8\r\nContent-Length: ⟨⟩\r\nConnection: close\r\n\r\n",
        "\r\nCache-Control: no-store\r\nReferrer-Policy: no-referrer\r\nX-Frame-Options: DENY",
        "\r\nContent-Type: text/html; charset=utf-8\r\nContent-Length: ⟨⟩\r\nConnection: close\r\n\r\n",
        "Bearer ⟨⟩", "WAARSCHUWING ⟨⟩", "CRASH in ⟨⟩: ⟨⟩", "Upload bewaard voor de volgende sync",
        "Gamekings voor Android TV — diagnose ⟨⟩", "── logboek (laatste regels) ──", "EEE d MMM HH:mm", "EEE d MMM yyyy HH:mm",
        "HH:mm", "d MMM", "d MMM yyyy", "dd-MM HH:mm", "dd-MM HH:mm:ss", "yyyy-MM-dd HH:mm", "yyyy-MM-dd'T'HH:mm:ss", "yyyyMMdd-HHmm",
        "UTC", "Locale", "Gemini", "YouTube", "Twitch", "%.1f MB", "aan", "uit", "Account",
        "[A-Za-z0-9_-]{20,200}", "[a-fA-F0-9]{32}:[A-Za-z0-9_-]{20,200}", "[0-9a-fA-F]{32}",
        "if(p){⟨⟩}", "p.pauseVideo()", "p.playVideo()", "\"aantal\"",
        "\nOpenbare afleveringsgegevens: ", "geen netwerk", "niet bereikbaar: ⟨⟩", "niet ingesteld",
        "NL", "buffert te lang", " over ", " Review", " Preview", "mede mogelijk gemaakt door", "; wv)", "multipart/form-data; boundary=⟨⟩", "⟨⟩=⟨⟩; Path=⟨⟩", "; Domain=⟨⟩", "; Max-Age=⟨⟩", "; Secure", "; HttpOnly",
        "Geef uitsluitend JSON {\"actie\":\"...\", \"waarde\":\"...\"}.",
    )

    /** Calls whose string arguments never reach the screen. */
    private val nietUi = Regex("""(Log\.[iwed]\(|logI\(|logW\(|Logboek\.regel\(|regel\(|appendLine\(|ActieDef\(|\bp\(|putExtra\(|getStringExtra\(|getBooleanExtra\(|getIntExtra\(|getLongExtra\(|setRequestProperty\(|require\(|Regex\(|SimpleDateFormat\(|ofPattern\(|assets\.open\(|getSharedPreferences\(|@Suppress\(|@SuppressLint\(|@Deprecated\(|IOException\(|==\s*$)""")

    private val repo = generateSequence(File("").absoluteFile) { it.parentFile }.first { File(it, "app/src/main/java/nl/okkies/gamekings").isDirectory }
    private val eigenMap = File(repo, "app/src/eigen/java/nl/okkies/gamekings")

    /** src/eigen is missing in the public export (git archive, export-ignore); then only main counts. */
    private fun eigenTabel(): List<Triple<String, String, String>>? = runCatching {
        val k = Class.forName("nl.okkies.gamekings.TaalEigen")
        @Suppress("UNCHECKED_CAST")
        k.getMethod("getREGELS").invoke(k.getField("INSTANCE").get(null)) as List<Triple<String, String, String>>
    }.getOrNull()

    private fun uiTeksten(map: File): List<Pair<String, String>> {
        val plak = Regex("\"\\s*\\+\\s*\"")
        return (map.listFiles { f -> f.extension == "kt" } ?: emptyArray()).filter { !it.name.startsWith("Taal") }.flatMap { f ->
            literals(f.readText().replace(plak, "")).filter { (tekst, voor) ->
                nederlandsUiAchtig(tekst) && tekst !in technisch && !nietUi.containsMatchIn(voor)
            }.map { f.name to it.first }
        }
    }

    @Test fun geenPriveTekstInMain() {
        if (!eigenMap.isDirectory) return
        val main = Taal.BASIS.map { it.first }.toSet()
        val inMain = uiTeksten(File(repo, "app/src/main/java/nl/okkies/gamekings")).map { it.second }.toSet()
        val eigen = uiTeksten(eigenMap).map { it.second }.toSet() + (eigenTabel()?.map { it.first } ?: emptyList())
        val lek = eigen.filter { it in main && it !in inMain }
        assertTrue("privétekst uit src/eigen staat in Taal.kt (main); zet hem in TaalEigen.kt:\n" + lek.joinToString("\n"), lek.isEmpty())
    }

    @Test fun alleUiTekstIsVertaald() {
        // Only the selected variant is on the test classpath. Private-source leakage
        // is independently checked by geenPriveTekstInMain, also in a mixed checkout.
        val variant = if (BuildConfig.EIGEN_BUILD) {
            Taal.erbij(requireNotNull(eigenTabel()))
            eigenMap
        } else File(repo,"app/src/community/java/nl/okkies/gamekings")
        assertTrue("Variant ontbreekt",variant.isDirectory)
        val bestanden = listOf(File(repo, "app/src/main/java/nl/okkies/gamekings"),variant)
        val missend = ArrayList<String>()
        var getoetst = 0
        // "a" + "b" (also across a line break) counts as one text, like the compiler sees it
        for (map in bestanden) for ((naam, tekst) in uiTeksten(map)) {
            getoetst++
            if (!Taal.bekend(tekst)) missend += "$naam: ${tekst.replace("\n", "\\n")}"
        }
        assertTrue("te weinig gevonden ($getoetst), klopt de scanner nog?", getoetst > 150)
        assertTrue("UI-tekst zonder vertaling in Taal.kt (of zet hem in 'technisch'):\n" + missend.joinToString("\n"), missend.isEmpty())
    }

    private fun nederlandsUiAchtig(s: String): Boolean {
        val zonder = s.replace("⟨⟩", "")
        if (zonder.count { it.isLetter() } < 2) return false
        if ("Content-Length" in zonder || "Content-Type" in zonder) return false   // raw HTTP headers
        if ("://" in zonder || zonder.startsWith("/") || zonder.startsWith(".")) return false
        if (Regex("""^[a-z0-9_:.\-]+$""").matches(zonder)) return false   // ids, keys, packages
        return ' ' in zonder || zonder.first().isUpperCase() || '…' in zonder || '\n' in zonder
    }

    /**
     * Kotlin string literals ("…", not raw """…""") with each template part (`$x`, `${…}`) as ⟨⟩, plus the code on the
     * same line before the literal. Literals nested inside a template are returned as well.
     */
    private fun literals(src: String): List<Pair<String, String>> {
        val uit = ArrayList<Pair<String, String>>()
        var i = 0
        fun regelVoor(pos: Int) = src.substring(src.lastIndexOf('\n', pos - 1) + 1, pos)
        fun overslaanCommentaar(): Boolean {
            if (src.startsWith("//", i)) { i = src.indexOf('\n', i).let { if (it < 0) src.length else it }; return true }
            if (src.startsWith("/*", i)) { i = src.indexOf("*/", i + 2).let { if (it < 0) src.length else it + 2 }; return true }
            return false
        }
        fun leesString(start: Int): Int {          // start = index after the opening quote; returns index after the closing quote
            val sb = StringBuilder()
            var j = start
            while (j < src.length && src[j] != '"') {
                val c = src[j]
                when {
                    c == '\\' -> { sb.append(when (src[j + 1]) { 'n' -> '\n'; 't' -> '\t'; 'r' -> '\r'; else -> src[j + 1] }); j += 2 }
                    c == '$' && j + 1 < src.length && src[j + 1] == '{' -> {
                        var diepte = 1; j += 2
                        while (j < src.length && diepte > 0) {
                            when (src[j]) {
                                '{' -> { diepte++; j++ }
                                '}' -> { diepte--; j++ }
                                '"' -> j = leesString(j + 1)
                                else -> j++
                            }
                        }
                        sb.append("⟨⟩")
                    }
                    c == '$' && j + 1 < src.length && (src[j + 1].isLetter() || src[j + 1] == '_') -> {
                        j++; while (j < src.length && (src[j].isLetterOrDigit() || src[j] == '_')) j++
                        sb.append("⟨⟩")
                    }
                    else -> { sb.append(c); j++ }
                }
            }
            uit += sb.toString() to regelVoor(start - 1)
            return j + 1
        }
        while (i < src.length) {
            if (overslaanCommentaar()) continue
            when {
                src.startsWith("\"\"\"", i) -> i = src.indexOf("\"\"\"", i + 3).let { if (it < 0) src.length else it + 3 }
                src[i] == '\'' -> i = src.indexOf('\'', i + if (src[i + 1] == '\\') 3 else 2) + 1
                src[i] == '"' -> i = leesString(i + 1)
                else -> i++
            }
        }
        return uit
    }

    private companion object {
        const val DISCLAIMER_NL = "Onofficiële fan-app, gemaakt door een kijker. Er gaat geen geld, commissie of affiliate naar de maker: " +
            "elke aankoop en elk Premium-abonnement gaat rechtstreeks naar Gamekings."
    }
}
