package nl.okkies.gamekings

import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.CookieManager
import java.net.CookiePolicy
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

/** Eén aflevering uit de WP-REST-API. */
data class Aflevering(
    val id: Long,
    val titel: String,
    val link: String,
    val gepubliceerdMs: Long,
    val premium: Boolean,
    val beeld: String?,
    val beeldGroot: String? = null,
    val samenvatting: String = "",
    val categorieen: List<Int> = emptyList(),
    /** Vault (YouTube) video id; null for gamekings.tv episodes. */
    val ytId: String? = null,
    val duurS: Long = 0,
    /** Vault series name, if any. */
    val reeks: String? = null,
) {
    /** The id the index and the API use: gk:<post id> or yt:<video id>. */
    val sleutel: String get() = if (ytId != null) "yt:$ytId" else "gk:$id"
}

/** Een programma (WordPress-categorie) met zijn naam. */
data class Programma(val id: Int, val naam: String)

data class Pagina(val items: List<Aflevering>, val totaalPaginas: Int)

/** Wat er afgespeeld wordt. */
sealed class Afspelen {
    /** [urls] = dezelfde mp4 op de CDN's in voorkeursvolgorde (regio eerst, zie [Ontleden.cdnVolgorde]). */
    data class Stream(val urls: List<String>, val titel: String, val duurMs: Long) : Afspelen()
    data class YouTube(val id: String) : Afspelen()
}

/** Een fout met een zin die zo op het scherm kan. */
open class Melding(zin: String) : Exception(zin)

/** Inloggen kan niet (geen login of verkeerde login): de app stuurt dan naar het inlogscherm. */
class LoginNodig(zin: String) : Melding(zin)

/**
 * gamekings.tv: lijst via de WordPress-REST-API (open), afspelen via de ingelogde pagina en de skiv-embed.
 * Eigen implementatie; geen code uit andere projecten overgenomen (zie README.md).
 * Niet thread-safe voor gelijktijdige logins: roep aan vanaf één werker.
 */
class Site(private val login: () -> Pair<String, String>?) {

    companion object {
        const val UA = "Mozilla/5.0 (Linux; Android 11; TV) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/127.0 Safari/537.36"
        const val BASIS = "https://www.gamekings.tv"
        const val CAT_VIDEOS = 3
        const val CAT_PREMIUM = 14543
        const val PER_PAGINA = 24
    }

    private val koekjes = CookieManager(null, CookiePolicy.ACCEPT_ALL)

    private fun ingelogd() = koekjes.cookieStore.cookies.any { it.name.startsWith("wordpress_logged_in") && !it.hasExpired() }

    /** GET of POST met eigen koekjesbeheer; redirects volgen we zelf, zodat koekjes uit een 302 meetellen. */
    private fun haal(url: String, post: String? = null, referer: String? = null): String {
        var adres = url
        var data = post
        repeat(6) {
            val c = URL(adres).openConnection() as HttpURLConnection
            c.instanceFollowRedirects = false
            c.connectTimeout = 10_000
            c.readTimeout = 20_000
            c.setRequestProperty("User-Agent", UA)
            c.setRequestProperty("Accept-Language", "nl,en;q=0.8")
            referer?.let { c.setRequestProperty("Referer", it) }
            val uri = URI(adres)
            koekjes.get(uri, emptyMap()).forEach { (k, v) -> v.forEach { c.addRequestProperty(k, it) } }
            if (data != null) {
                c.requestMethod = "POST"
                c.doOutput = true
                c.setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
                c.outputStream.use { it.write(data!!.toByteArray()) }
            }
            try {
                val code = c.responseCode
                koekjes.put(uri, c.headerFields.filterKeys { it != null })
                if (code in 300..399) {
                    adres = URL(URL(adres), c.getHeaderField("Location") ?: throw IOException("redirect zonder Location")).toString()
                    data = null
                    return@repeat
                }
                val stroom = if (code >= 400) c.errorStream else c.inputStream
                val tekst = stroom?.bufferedReader()?.use { it.readText() } ?: ""
                if (code >= 400) throw IOException("HTTP $code")
                return tekst
            } finally {
                c.disconnect()
            }
        }
        throw IOException("te veel redirects")
    }

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

    fun afleveringen(categorie: Int, pagina: Int, zoek: String?, perPagina: Int = PER_PAGINA, grens:Long?=null, ouder:Boolean=true): Pagina {
        val q = buildString {
            append("$BASIS/wp-json/wp/v2/posts?categories=$categorie&per_page=$perPagina&page=$pagina")
            append("&_embed=wp:featuredmedia&_fields=id,date_gmt,link,title,excerpt,categories,_links.wp:featuredmedia,_embedded")
            if(grens!=null) {
                val tijd=SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.ROOT).apply { timeZone=TimeZone.getTimeZone("UTC") }.format(java.util.Date(grens))
                append(if(ouder) "&before=" else "&order=asc&after=")
                append(enc(tijd))
            }
            if (!zoek.isNullOrBlank()) append("&search=").append(enc(zoek.trim()))
        }
        val c = open(q)
        try {
            val code = c.responseCode
            // WP geeft 400 'rest_post_invalid_page_number' voorbij de laatste pagina
            if (code == 400) return Pagina(emptyList(), pagina - 1)
            if (code != 200) throw Melding("Gamekings antwoordt niet (HTTP $code)")
            val totaal = c.getHeaderField("X-WP-TotalPages")?.toIntOrNull() ?: pagina
            val arr = JSONArray(c.inputStream.bufferedReader().use { it.readText() })
            return Pagina((0 until arr.length()).map { aflevering(arr.getJSONObject(it)) }, totaal)
        } finally {
            c.disconnect()
        }
    }

    private fun open(url: String) = (URL(url).openConnection() as HttpURLConnection).apply {
        connectTimeout = 10_000; readTimeout = 20_000
        setRequestProperty("User-Agent", UA)
    }

    fun shopArtikel():JSONObject? {
        val html=json(SHOP_URL)
        val deel=html.substringAfter("href=\"/products/","")
        val naam=deel.substringBefore('"').takeIf { it.matches(Regex("[a-z0-9-]+")) } ?: return null
        val beeld=Regex("""//gamekingsmerch\.myshopify\.com/cdn/shop/(?:files|products)/[^" '\\<>]+?\.(?:png|jpg|webp)""")
            .find(deel)?.value ?: return null
        return JSONObject().put("url",SHOP_URL+"products/"+naam).put("titel",naam.replace('-',' '))
            .put("beeld","https:"+beeld)
    }

    fun nerd()=feed("UCJNHDVwzwloz_ljUO5WJfEw")
    fun gamekings()=feed("UCOy1SAoOFMqd9zrNFYwIk9Q")
    private fun feed(kanaal:String):List<Aflevering> {
        val rss=json("https://www.youtube.com/feeds/videos.xml?channel_id=$kanaal")
        return rss.split("<entry>").drop(1).mapNotNull { regel ->
            fun veld(k:String) = Ontleden.schoon(regel.substringAfter("<$k>","").substringBefore("</$k>"))
            val id=veld("yt:videoId").takeIf { it.matches(Regex("[a-zA-Z0-9_-]{11}")) } ?: return@mapNotNull null
            Aflevering(Ontleden.vaultId(id),veld("title"),"https://www.youtube.com/watch?v=$id",
                runCatching { java.time.Instant.parse(veld("published")).toEpochMilli() }.getOrDefault(0L),
                false,"https://i.ytimg.com/vi/$id/hqdefault.jpg",samenvatting=veld("media:description"),ytId=id)
        }
    }

    fun reacties(post:Long,url:String):JSONObject {
        require(post>0 && url.startsWith("$BASIS/"))
        val ident=enc("$post $BASIS/?p=$post")
        val html=json("https://disqus.com/embed/comments/?base=default&f=gamekings&t_i=$ident&t_u="+enc(url))
        return disqus(html)
    }

    fun premium():Boolean {
        if(login()==null) return false
        if(!ingelogd()) inloggen()
        val a=afleveringen(CAT_PREMIUM,1,null,1).items.first()
        require(a.link.startsWith("$BASIS/"))
        return Ontleden.bron(haal(a.link)) is Ontleden.Bron.Skiv
    }

    private fun json(url: String): String {
        val c = open(url)
        try {
            val code = c.responseCode
            if (code != 200) throw Melding("Gamekings antwoordt niet (HTTP $code)")
            return c.inputStream.bufferedReader().use { it.readText() }
        } finally { c.disconnect() }
    }

    /**
     * De programma's die nu lopen, nieuwste eerst: de categorieën van de nieuwste 100 video's (5 kB, ~2 maanden
     * terug, gemeten 19-12-2026) met de namen uit de categorielijst. Zie [Ontleden.programmas].
     */
    fun programmas(): List<Programma> {
        val cats = JSONArray(json("$BASIS/wp-json/wp/v2/categories?per_page=100&hide_empty=true&_fields=id,name"))
        val namen = (0 until cats.length()).associate { cats.getJSONObject(it).let { o -> o.getInt("id") to Ontleden.schoon(o.optString("name")) } }
        val posts = JSONArray(json("$BASIS/wp-json/wp/v2/posts?categories=$CAT_VIDEOS&per_page=100&_fields=categories"))
        val lijst = (0 until posts.length()).map { i ->
            val a = posts.getJSONObject(i).optJSONArray("categories")
            if (a == null) emptyList() else (0 until a.length()).map { a.optInt(it) }
        }
        return Ontleden.programmas(lijst, namen.keys).map { Programma(it, namen.getValue(it)) }
    }

    private val datum = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.ROOT).apply { timeZone = TimeZone.getTimeZone("UTC") }

    private fun aflevering(p: JSONObject): Aflevering {
        val arr = p.optJSONArray("categories")
        val cats = if (arr == null) emptyList() else (0 until arr.length()).map { arr.optInt(it) }
        val premium = CAT_PREMIUM in cats
        val media = p.optJSONObject("_embedded")?.optJSONArray("wp:featuredmedia")?.optJSONObject(0)
        val maten = media?.optJSONObject("media_details")?.optJSONObject("sizes")
        val beeld = listOf("medium_large", "large", "post-image", "full")
            .firstNotNullOfOrNull { maten?.optJSONObject(it)?.optString("source_url")?.takeIf { s -> s.isNotEmpty() } }
            ?: media?.optString("source_url")?.takeIf { it.isNotEmpty() }
        val groot = listOf("large", "post-image", "full")
            .firstNotNullOfOrNull { maten?.optJSONObject(it)?.optString("source_url")?.takeIf { s -> s.isNotEmpty() } } ?: beeld
        val uittreksel = Ontleden.schoon((p.optJSONObject("excerpt")?.optString("rendered") ?: "").replace(Regex("<[^>]+>"), " ")
            .replace(Regex("\\s+"), " "))
        val ms = runCatching { synchronized(datum) { datum.parse(p.optString("date_gmt"))!!.time } }.getOrDefault(0L)
        return Aflevering(
            id = p.getLong("id"),
            titel = Ontleden.schoon(p.optJSONObject("title")?.optString("rendered") ?: ""),
            link = p.getString("link"),
            gepubliceerdMs = ms,
            premium = premium,
            beeld = beeld,
            beeldGroot = groot,
            samenvatting = uittreksel,
            categorieen = cats,
        )
    }

    /** One episode by WordPress id (for the API action "speel" with only an id). */
    fun post(id: Long): Aflevering = aflevering(JSONObject(json(
        "$BASIS/wp-json/wp/v2/posts/$id?_embed=wp:featuredmedia&_fields=id,date_gmt,link,title,excerpt,categories,_links.wp:featuredmedia,_embedded")))

    /**
     * Newest topics on the site, all categories (GK Daily, reviews, EvdWL, …): title, link, publish time.
     * Not category 1 "uncategorized" any more: written news stopped there in January 2025 (measured 20-12-2026,
     * newest post 11-09-2026), and their "nieuws" category only carries merch announcements.
     */
    fun nieuws(aantal: Int = 20): List<Nieuwskop> {
        val a = JSONArray(json("$BASIS/wp-json/wp/v2/posts?per_page=$aantal&_fields=title,link,date_gmt"))
        return (0 until a.length()).map { a.getJSONObject(it).let { o ->
            Nieuwskop(Ontleden.schoon(o.optJSONObject("title")?.optString("rendered") ?: ""), o.optString("link"), Ontleden.gmtMs(o.optString("date_gmt")))
        } }.sortedByDescending { it.gepubliceerdMs }
    }

    /**
     * An article for the app's own reading view: the post (title, date, header picture, video or not) plus its body
     * HTML, from the REST API by slug. An API call, not a page view; the one real page visit is the hidden WebView.
     */
    fun artikel(link: String): Pair<Aflevering, String> {
        val a = JSONArray(json("$BASIS/wp-json/wp/v2/posts?slug=${enc(Artikeltekst.slug(link))}&_embed=wp:featuredmedia" +
            "&_fields=id,date_gmt,link,title,excerpt,content,categories,_links.wp:featuredmedia,_embedded"))
        if (a.length() == 0) throw Melding("Dit artikel staat niet (meer) op Gamekings.")
        val p = a.getJSONObject(0)
        return aflevering(p) to (p.optJSONObject("content")?.optString("rendered") ?: "")
    }

    /** Inloggen zoals WordPress het wil: eerst /my-account/ voor de testcookie, dan wp-login.php. */
    @Synchronized fun inloggen(gegevens: Pair<String,String>? = login()) {
        val (gebruiker, wachtwoord) = gegevens ?: throw LoginNodig("Nog geen Gamekings-login ingesteld.")
        vergeetSessie()
        haal("$BASIS/my-account/")
        val form = "log=${enc(gebruiker)}&pwd=${enc(wachtwoord)}&rememberme=forever&wp-submit=Inloggen&testcookie=1" +
            "&redirect_to=${enc("$BASIS/my-account/")}"
        haal("$BASIS/wp-login.php", post = form, referer = "$BASIS/my-account/")
        if (!ingelogd()) throw LoginNodig("Inloggen bij Gamekings mislukt. Klopt de gebruikersnaam en het wachtwoord?")
    }

    fun vergeetSessie() = koekjes.cookieStore.removeAll()

    /**
     * The app's gamekings.tv session as Set-Cookie lines for the article WebView, so a premium article opens as
     * a logged-in visit. Logs in first only when there is no session yet (one login, never an article hit).
     */
    fun webKoekjes(): List<String> {
        if (!ingelogd() && login() != null) runCatching { inloggen() }
        return koekjes.cookieStore.cookies.filter { !it.hasExpired() && (it.domain ?: "").trimStart('.').endsWith("gamekings.tv") }.map { c ->
            buildString {
                append("${c.name}=${c.value}; Path=${c.path ?: "/"}")
                c.domain?.let { append("; Domain=$it") }
                if (c.maxAge > 0) append("; Max-Age=${c.maxAge}")
                if (c.secure) append("; Secure")
                if (c.isHttpOnly) append("; HttpOnly")
            }
        }
    }

    /** Zoekt uit hoe een aflevering af te spelen is. Premium: login, pagina, skiv-embed met Referer gamekings.tv. */
    fun afspelen(a: Aflevering): Afspelen {
        val vers = a.premium && !ingelogd()
        if (vers) inloggen()
        var pagina = haal(a.link)
        var bron = Ontleden.bron(pagina)
        if (bron is Ontleden.Bron.Afgeschermd && !vers) {
            inloggen()
            pagina = haal(a.link)
            bron = Ontleden.bron(pagina)
        }
        return when (bron) {
            is Ontleden.Bron.YouTube -> Afspelen.YouTube(bron.id)
            is Ontleden.Bron.Afgeschermd -> throw Melding("Ingelogd, maar geen toegang tot deze aflevering. Controleer je Premium-toegang.")
            is Ontleden.Bron.Geen -> throw Melding("Geen video gevonden op deze pagina.")
            is Ontleden.Bron.Skiv -> {
                // Zonder deze Referer geeft skiv alleen {"regions": …} zonder url (gemeten 19-12-2026).
                val embed = haal(bron.embedUrl, referer = "$BASIS/")
                val json = Ontleden.setData(embed)?.let { runCatching { JSONObject(it) }.getOrNull() }
                val url = json?.optString("url")?.takeIf { it.startsWith("http") }
                    ?: throw Melding("De videospeler van Gamekings is veranderd; deze app moet bijgewerkt worden.")
                val regios = json.optJSONArray("regions")?.let { r -> (0 until r.length()).map { r.optString(it) }.filter { it.isNotEmpty() } }.orEmpty()
                Afspelen.Stream(Ontleden.cdnVolgorde(url, regios), Ontleden.schoon(json.optString("title", a.titel)),
                    (json.optDouble("duration", 0.0) * 1000).toLong())
            }
        }
    }
}
