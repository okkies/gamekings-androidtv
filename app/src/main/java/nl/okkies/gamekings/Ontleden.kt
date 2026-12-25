package nl.okkies.gamekings

/**
 * Alles wat uit HTML van gamekings.tv en skiv.com gevist wordt, zonder Android-afhankelijkheden
 * (zo testbaar met gewone JUnit). Routes gemeten op 19-12-2026.
 */
/** One news headline: title, article link, publish time (epoch ms, 0 = unknown). */
data class Nieuwskop(val titel: String, val link: String, val gepubliceerdMs: Long)

object Ontleden {
    fun startSeconden(expliciet: Long?, positie: Long, duur: Long): Long =
        expliciet?.coerceAtLeast(0) ?: (hervatPositie(positie,duur) / 1000)

    fun geldigeLink(tekst: String): Boolean = runCatching {
        val uri = java.net.URI(tekst)
        uri.scheme?.lowercase() in listOf("https","http") && !uri.host.isNullOrBlank() && uri.userInfo == null
    }.getOrDefault(false)

    /** WordPress date_gmt ("2026-12-20T11:32:05", UTC without zone) → epoch ms; 0 when missing or broken. */
    fun gmtMs(s: String?): Long = runCatching { java.time.LocalDateTime.parse(s!!.take(19)).toInstant(java.time.ZoneOffset.UTC).toEpochMilli() }.getOrDefault(0L)

    /** "vandaag 11:32", "gisteren 18:05", "za 12 dec 09:15", another year "za 12 dec 2024 09:15" (Dutch, local time). */
    fun wanneer(ms: Long, nu: Long = System.currentTimeMillis(), zone: java.time.ZoneId = java.time.ZoneId.systemDefault()): String {
        if (ms <= 0) return ""
        val nl = java.util.Locale("nl", "NL")
        val t = java.time.Instant.ofEpochMilli(ms).atZone(zone)
        val dag = java.time.Instant.ofEpochMilli(nu).atZone(zone).toLocalDate()
        val uur = t.format(java.time.format.DateTimeFormatter.ofPattern("HH:mm", nl))
        return when (t.toLocalDate()) {
            dag -> "vandaag $uur"
            dag.minusDays(1) -> "gisteren $uur"
            // without the abbreviation dots CLDR adds ("dec."), also not the same on every Android version
            else -> t.format(java.time.format.DateTimeFormatter.ofPattern(if (t.year == dag.year) "EEE d MMM HH:mm" else "EEE d MMM yyyy HH:mm", nl)).replace(".", "")
        }
    }

    /** Only gamekings.tv pages open in the article screen (https, the site itself or a subdomain). */
    fun isGamekingsUrl(u: String): Boolean {
        val m = Regex("""^https://([a-z0-9.-]+)(/.*)?$""", RegexOption.IGNORE_CASE).find(u.trim()) ?: return false
        val host = m.groupValues[1].lowercase()
        return host == "gamekings.tv" || host.endsWith(".gamekings.tv")
    }


    /** Waar de video van een aflevering zit. */
    sealed class Bron {
        /** Premium: skiv-embed; de mp4-url staat in player.setData() van die embed. */
        data class Skiv(val embedUrl: String) : Bron()
        /** Gratis video: de site speelt hem af via YouTube. */
        data class YouTube(val id: String) : Bron()
        /** Op de plek van de video staat een inlogformulier: niet ingelogd of abonnement verlopen. */
        object Afgeschermd : Bron()
        object Geen : Bron()
    }

    private val EMBED = Regex("""<iframe[^>]+src="(https://skiv\.com/embed/[^"]+)"""")
    private val SPELER = Regex("""<div[^>]*id="videoplayer"[^>]*>""", RegexOption.DOT_MATCHES_ALL)
    private val DATA_URL = Regex("""data-url=['"]([^'"]+)['"]""")
    private val YT_ID = Regex("""(?:youtu\.be/|[?&]v=|/embed/|/shorts/)([A-Za-z0-9_-]{11})""")

    fun bron(pagina: String): Bron {
        EMBED.find(pagina)?.let { return Bron.Skiv(it.groupValues[1].replace("&amp;", "&")) }
        SPELER.find(pagina)?.value?.let { div ->
            if (div.contains("youtube")) {
                DATA_URL.find(div)?.groupValues?.get(1)?.let { youtubeId(it) }?.let { return Bron.YouTube(it) }
            }
        }
        if (pagina.contains("user_pass")) return Bron.Afgeschermd
        return Bron.Geen
    }

    fun youtubeId(url: String): String? = YT_ID.find(url)?.groupValues?.get(1)

    /**
     * Het eerste argument van `player.setData(...)` als JSON-tekst, met gebalanceerde accolades
     * (strings en escapes meegeteld). Null als de aanroep er niet is.
     * Let op: zonder Referer gamekings.tv geeft skiv hier alleen `{"regions": [...]}` zonder url.
     */
    fun setData(embed: String): String? {
        val start = embed.indexOf("player.setData(")
        if (start < 0) return null
        val open = embed.indexOf('{', start)
        if (open < 0) return null
        var diepte = 0
        var inString = false
        var escape = false
        for (i in open until embed.length) {
            val c = embed[i]
            if (inString) {
                when {
                    escape -> escape = false
                    c == '\\' -> escape = true
                    c == '"' -> inString = false
                }
                continue
            }
            when (c) {
                '"' -> inString = true
                '{' -> diepte++
                '}' -> { diepte--; if (diepte == 0) return embed.substring(open, i + 1) }
            }
        }
        return null
    }

    /**
     * CDN-volgorde zoals de skiv-speler hem kiest: eerst `cdn-<eerste regio>`, dan `cdn`, dan de overige regio's.
     * Gemeten 19-12-2026: een nieuw bestand van 4,9 GB kwam via cdn.skiv.com met ~2 Mbit/s (ExoPlayer liep vast
     * of las een afgebroken atom), via cdn-eu.skiv.com met ~39 Mbit/s.
     */
    fun cdnVolgorde(url: String, regios: List<String>): List<String> {
        val m = Regex("""^(https?://)([^./]+)(\.[^/]+)(/.*)?$""").find(url) ?: return listOf(url)
        val (schema, eerste, rest, pad) = m.destructured
        if (eerste != "cdn") return listOf(url)
        val labels = (regios.take(1).map { "cdn-$it" } + "cdn" + regios.drop(1).map { "cdn-$it" }).distinct()
        return labels.map { "$schema$it$rest$pad" }
    }

    const val DAG_MS = 24L * 60 * 60 * 1000
    /** Het bolletje staat bij afleveringen die nog nooit geopend zijn en hoogstens zo oud zijn. */
    const val NIEUW_DAGEN = 30

    fun nieuw(gepubliceerdMs: Long, nuMs: Long, geopend: Boolean): Boolean =
        !geopend && gepubliceerdMs > 0 && nuMs - gepubliceerdMs <= NIEUW_DAGEN * DAG_MS

    /** Waar het afspelen begint: niet voor een paar seconden, en niet als hij bijna af was. */
    fun hervatPositie(positieMs: Long, duurMs: Long): Long = when {
        positieMs < 15_000 -> 0
        duurMs > 0 && positieMs > duurMs - 30_000 -> 0
        else -> positieMs
    }

    /** Hoe ver hij is, 0..1, voor het balkje onder de tegel. */
    fun voortgang(positieMs: Long, duurMs: Long): Float =
        if (duurMs <= 0 || positieMs <= 0) 0f else (positieMs.toFloat() / duurMs).coerceIn(0f, 1f)

    /** Stapgrootte bij vasthouden van links/rechts: 10 s, oplopend tot 60 s. */
    fun spoelStap(herhaling: Int): Long = (10_000L * (1 + herhaling / 5)).coerceAtMost(60_000L)

    fun tijd(ms: Long): String {
        val s = ms / 1000
        val u = s / 3600
        val m = (s % 3600) / 60
        val sec = s % 60
        return if (u > 0) "%d:%02d:%02d".format(u, m, sec) else "%d:%02d".format(m, sec)
    }

    /** Categorieën die geen programma zijn: de koepel, restbakken en Premium (die krijgt een eigen rij). */
    val GEEN_PROGRAMMA = setOf(1, 3, 15, 23, 6047, 8071, 9996, 13312, 14543)

    /**
     * Welke programma's een eigen rij krijgen: elke categorie die voorkomt in de nieuwste video's
     * ([posts] = categorieën per post, nieuwste eerst), in de volgorde van hun nieuwste aflevering.
     * Zo komt een nieuw programma vanzelf erbij en zakt een gestopt programma vanzelf weg.
     */
    fun programmas(posts: List<List<Int>>, bekend: Set<Int>): List<Int> {
        val uit = LinkedHashSet<Int>()
        for (cats in posts) for (c in cats) if (c !in GEEN_PROGRAMMA && c in bekend) uit.add(c)
        return uit.toList()
    }

    /** "GK Daily: Vier no-shows" in de rij GK Daily wordt "Vier no-shows"; de rijkop zegt het al. */
    fun zonderVoorvoegsel(titel: String, programma: String?, reeks: String? = null): String {
        if (programma.isNullOrBlank()) return titel
        for (kop in listOfNotNull("$programma:", reeks)) {
            if (titel.startsWith(kop, ignoreCase = true)) return titel.substring(kop.length).trim().ifEmpty { titel }
        }
        return titel
    }

    /**
     * Vast voorvoegsel van een programmarij dat niet de programmanaam is, zoals "EvdWL:" bij Einde van de week
     * vrijdag: het stuk tot en met de eerste dubbele punt (hoogstens 16 tekens) dat in minstens twee titels en
     * een derde van de rij terugkomt. Een losse gamenaam ("GTA 6: …") haalt die drempel niet.
     */
    fun reeksVoorvoegsel(titels: List<String>): String? {
        val koppen = titels.mapNotNull { t -> t.indexOf(':').takeIf { it in 1..16 }?.let { t.substring(0, it + 1) } }
        val (kop, n) = koppen.groupingBy { it.lowercase() }.eachCount().maxByOrNull { it.value } ?: return null
        return if (n >= 2 && n * 3 >= titels.size) koppen.first { it.lowercase() == kop } else null
    }

    /** "nog 31 min" voor het uitgelicht-paneel; leeg als de duur onbekend is. */
    fun resterend(positieMs: Long, duurMs: Long): String {
        if (duurMs <= 0) return ""
        val min = ((duurMs - positieMs).coerceAtLeast(0) + 59_999) / 60_000
        return "nog $min min"
    }

    /** HTML-entiteiten die WordPress in titels zet. */
    fun schoon(t: String): String = t
        .replace(Regex("&#(\\d+);")) { m -> m.groupValues[1].toIntOrNull()?.let { String(Character.toChars(it)) } ?: m.value }
        .replace(Regex("&#x([0-9a-fA-F]+);")) { m -> m.groupValues[1].toIntOrNull(16)?.let { String(Character.toChars(it)) } ?: m.value }
        .replace("&amp;", "&").replace("&quot;", "\"").replace("&lt;", "<").replace("&gt;", ">")
        .replace("&nbsp;", " ").replace('\u00a0', ' ').replace("[&hellip;]", "…").replace("&hellip;", "…").trim()

    /** Watched to the end: within 30 s of the end (same edge as [hervatPositie]). */
    fun isAf(positieMs: Long, duurMs: Long): Boolean = duurMs > 0 && positieMs > duurMs - 30_000

    /** Stable negative id for a Vault video, so it can live next to WordPress post ids (always positive). */
    fun vaultId(ytId: String): Long {
        var h = 1125899906842597L
        for (c in ytId) h = 31 * h + c.code
        return -((h and Long.MAX_VALUE) or 1L)
    }

    /**
     * Merge rule for watch progress: the newest complete record wins.
     * Returns the record to keep.
     */
    fun nieuweStand(hier: Stand?, id: Long, positie: Long, duur: Long, nu: Long): Stand? {
        val af = hier?.af == true || isAf(positie,duur)
        if (hier != null && hier.posMs == positie && hier.af == af) return null
        return Stand("gk:$id",positie,duur,af,"",maxOf(nu,(hier?.gezetMs ?: 0L)+1))
    }

    fun samenvoegen(hier: Stand?, daar: Stand): Stand {
        if (hier == null) return daar
        return if (daar.gezetMs > hier.gezetMs) daar else hier
    }

    /** "verder bij 12:04 (tv B)" when the winning position came from another tv, else "". */
    fun verderBij(s: Stand?, dezeTv: String): String {
        if (s == null || s.af || s.tv.isEmpty() || s.tv == dezeTv) return ""
        val pos = hervatPositie(s.posMs, s.duurMs)
        return if (pos > 0) "verder bij ${tijd(pos)} (${s.tv})" else ""
    }
}

/** The Konami code over the last presses: a ring of the last eight keys, a pause of more than 10 s starts over. */
class Konami(private val pauzeMs: Long = 10_000) {
    private val code = listOf(19, 19, 20, 20, 21, 22, 21, 22)
    private val laatste = ArrayDeque<Int>()
    private var vorigeMs = Long.MIN_VALUE

    /** One key press (keyCode, event time in ms); true exactly when it completes the code. */
    fun druk(toets: Int, ms: Long): Boolean {
        if (vorigeMs != Long.MIN_VALUE && ms - vorigeMs > pauzeMs) laatste.clear()
        vorigeMs = ms
        laatste.addLast(toets)
        while (laatste.size > code.size) laatste.removeFirst()
        if (laatste.toList() != code) return false
        laatste.clear()
        return true
    }
}

/** One block of an article body, for the app's own reading view (0.2.0.4). Inline HTML stays (bold, links). */
sealed class Blok {
    data class Kop(val html: String) : Blok()
    data class Alinea(val html: String) : Blok()
    data class Beeld(val url: String) : Blok()
    data class Video(val ytId: String) : Blok()
}

/**
 * The body of a WordPress post (content.rendered) as blocks: headings, paragraphs and list items as text, pictures,
 * YouTube embeds as video. Other embeds (podcast players, ads, scripts) are left out: the reading view shows text.
 */
object Artikeltekst {
    private val blok = Regex("""<(h[1-6]|p|li|blockquote)\b[^>]*>(.*?)</\1\s*>|<img\b[^>]*>|<iframe\b[^>]*>""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
    private val img = Regex("""<img\b[^>]*>""", RegexOption.IGNORE_CASE)
    private val yt = Regex("""youtube(?:-nocookie)?\.com/embed/([A-Za-z0-9_-]{11})""")

    fun blokken(html: String): List<Blok> = blok.findAll(html).flatMap { m ->
        val tag = m.groupValues[1].lowercase()
        when {
            m.value.startsWith("<iframe", true) -> listOfNotNull(yt.find(m.value)?.let { Blok.Video(it.groupValues[1]) })
            m.value.startsWith("<img", true) -> listOfNotNull(beeld(m.value)?.let { Blok.Beeld(it) })
            else -> {
                val binnen = m.groupValues[2]
                val plaatjes = img.findAll(binnen).mapNotNull { beeld(it.value) }.map { Blok.Beeld(it) }.toList()
                val video = yt.find(binnen)?.let { listOf(Blok.Video(it.groupValues[1])) }.orEmpty()
                val tekst = binnen.replace(img, "").replace(Regex("<iframe\\b.*?</iframe>", RegexOption.DOT_MATCHES_ALL), "").trim()
                val leeg = tekst.replace(Regex("<[^>]+>"), "").replace("&nbsp;", " ").isBlank()
                val t = when { leeg -> emptyList(); tag.startsWith("h") -> listOf(Blok.Kop(tekst)); tag == "li" -> listOf(Blok.Alinea("• $tekst")); else -> listOf(Blok.Alinea(tekst)) }
                plaatjes + video + t
            }
        }
    }.toList()

    /** The picture's address: data-src (lazy loading) before src; never a data: placeholder. */
    private fun beeld(tag: String): String? = listOf("data-src", "src").firstNotNullOfOrNull { a ->
        Regex("""\b$a="([^"]+)"""").find(tag)?.groupValues?.get(1)?.replace("&amp;", "&")?.takeIf { it.startsWith("http") }
    }

    /** The slug of a gamekings.tv post link (last path segment), for the REST lookup. */
    fun slug(link: String): String = link.trimEnd('/').substringAfterLast('/').substringBefore('?')
}
