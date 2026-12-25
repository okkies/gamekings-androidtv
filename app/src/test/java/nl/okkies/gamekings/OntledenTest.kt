package nl.okkies.gamekings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OntledenTest {
    @Test fun premiumPaginaGeeftSkivEmbed() {
        val h = """<div><iframe class="x" src="https://skiv.com/embed/Q7jqdpA?search=0&amp;links=0&amp;logo=0" allow="x"></iframe></div>"""
        assertEquals(Ontleden.Bron.Skiv("https://skiv.com/embed/Q7jqdpA?search=0&links=0&logo=0"), Ontleden.bron(h))
    }

    @Test fun gratisPaginaGeeftYouTube() {
        val h = """<div class="video">  <div
            id="videoplayer"
            data-autoplay="false"
            data-type="youtube"
            data-color="0567D8"
            data-url='https://youtu.be/hZ1kgFvYi8M'
            data-thumb='https://www.gamekings.tv/x.jpg'></div>"""
        assertEquals(Ontleden.Bron.YouTube("hZ1kgFvYi8M"), Ontleden.bron(h))
    }

    @Test fun inlogformulierIsAfgeschermd() {
        assertEquals(Ontleden.Bron.Afgeschermd, Ontleden.bron("""<form><input name="user_pass" type="password"></form>"""))
        assertEquals(Ontleden.Bron.Geen, Ontleden.bron("<p>niets</p>"))
    }

    @Test fun setDataMetGeneste() {
        val e = """player.setData(
        {"title": "A {b} \"c\"", "url": "https://cdn.skiv.com/x/videos/video.mp4", "meta": {"x": 1}},
        {time: args.get('start') || 0},
      );"""
        val j = Ontleden.setData(e)!!
        assertTrue(j.startsWith("{\"title\"") && j.endsWith("{\"x\": 1}}"))
    }

    @Test fun setDataZonderReferer() {
        assertEquals("""{"regions": ["eu", "na"]}""", Ontleden.setData("""player.setData(
        {"regions": ["eu", "na"]},
        {time: 0},)"""))
        assertNull(Ontleden.setData("geen speler"))
    }

    @Test fun nieuwBolletje() {
        val nu = 1_800_000_000_000L
        assertTrue(Ontleden.nieuw(nu - 2 * Ontleden.DAG_MS, nu, false))
        assertTrue(!Ontleden.nieuw(nu - 2 * Ontleden.DAG_MS, nu, true))
        assertTrue(!Ontleden.nieuw(nu - 31 * Ontleden.DAG_MS, nu, false))
    }

    @Test fun hervatten() {
        assertEquals(0L, Ontleden.hervatPositie(10_000, 3_600_000))
        assertEquals(754_000L, Ontleden.hervatPositie(754_000, 3_600_000))
        assertEquals(0L, Ontleden.hervatPositie(3_590_000, 3_600_000))
    }

    @Test fun spoelenVersnelt() {
        assertEquals(10_000L, Ontleden.spoelStap(0))
        assertEquals(20_000L, Ontleden.spoelStap(5))
        assertEquals(60_000L, Ontleden.spoelStap(100))
    }

    @Test fun titelsSchoon() {
        assertEquals("Red Dead & Transformers", Ontleden.schoon("Red Dead &#038; Transformers"))
        assertEquals("1:02:03", Ontleden.tijd(3_723_000))
        assertEquals("youtubeId", "dQw4w9WgXcQ", Ontleden.youtubeId("https://www.youtube.com/watch?v=dQw4w9WgXcQ&t=1"))
    }

    @Test fun cdnRegioEerst() {
        assertEquals(
            listOf("https://cdn-eu.skiv.com/a/b?v=1", "https://cdn.skiv.com/a/b?v=1", "https://cdn-na.skiv.com/a/b?v=1"),
            Ontleden.cdnVolgorde("https://cdn.skiv.com/a/b?v=1", listOf("eu", "na")))
        assertEquals(listOf("https://cdn.skiv.com/x"), Ontleden.cdnVolgorde("https://cdn.skiv.com/x", emptyList()))
        assertEquals(listOf("https://elders.example/x"), Ontleden.cdnVolgorde("https://elders.example/x", listOf("eu")))
    }

    @Test fun programmasInVolgordeVanNieuwste() {
        val posts = listOf(listOf(3, 14543, 14932), listOf(3, 16085), listOf(3, 14932), listOf(3, 23, 31), listOf(3, 99))
        assertEquals(listOf(14932, 16085, 31), Ontleden.programmas(posts, setOf(14932, 16085, 31, 23, 14543)))
    }

    @Test fun voorvoegselWeg() {
        assertEquals("Vier opvallende no-shows", Ontleden.zonderVoorvoegsel("GK Daily: Vier opvallende no-shows", "GK Daily"))
        assertEquals("EvdWL: GTA 6", Ontleden.zonderVoorvoegsel("EvdWL: GTA 6", "Einde van de week vrijdag"))
        assertEquals("GK Daily:", Ontleden.zonderVoorvoegsel("GK Daily:", "GK Daily"))
        assertEquals("x", Ontleden.zonderVoorvoegsel("x", null))
        assertEquals("GTA 6", Ontleden.zonderVoorvoegsel("EvdWL: GTA 6", "Einde van de week vrijdag", "EvdWL:"))
    }

    @Test
    fun reeksVoorvoegselAlleenAlsHetTerugkomt() {
        val evdwl = listOf("EvdWL: de laatste editie", "EvdWL: GTA 6 sloopt", "EvdWL over The Witcher 4", "evdwl: Iron Man")
        assertEquals("EvdWL:", Ontleden.reeksVoorvoegsel(evdwl))
        assertNull(Ontleden.reeksVoorvoegsel(listOf("GTA 6: trailer", "Zelda: review", "Mario Kart")))
        assertNull(Ontleden.reeksVoorvoegsel(listOf("EvdWL: één", "a", "b", "c", "d", "e", "f")))
        assertNull(Ontleden.reeksVoorvoegsel(emptyList()))
    }

    @Test fun resterendeMinuten() {
        assertEquals("nog 31 min", Ontleden.resterend(14 * 60_000L, 45 * 60_000L))
        assertEquals("", Ontleden.resterend(0, 0))
    }

    // ── Watch-progress sync: last stopped wins, watched stays watched.
    private fun st(pos: Long, af: Boolean, tv: String, t: Long) = Stand("gk:1", pos, 3_600_000, af, tv, t)

    @Test fun laatstGestoptWint() {
        assertEquals(st(900_000, false, "tv B", 20), Ontleden.samenvoegen(st(300_000, false, "tv A", 10), st(900_000, false, "tv B", 20)))
        assertEquals(st(300_000, false, "tv A", 30), Ontleden.samenvoegen(st(300_000, false, "tv A", 30), st(900_000, false, "tv B", 20)))
        assertEquals(st(5, false, "x", 1), Ontleden.samenvoegen(null, st(5, false, "x", 1)))
    }

    @Test fun nietBekekenWintOokNaVertraagdeUpload() {
        val oud = st(3_590_000, true, "tv A", 10)
        val reset = st(0, false, "tv B", 20)
        assertEquals(reset, Ontleden.samenvoegen(oud, reset))
        assertEquals(reset, Ontleden.samenvoegen(reset, oud))
        assertEquals(reset, Ontleden.samenvoegen(reset, oud.copy(gezetMs = 20)))
        assertTrue(Ontleden.samenvoegen(reset, oud.copy(gezetMs = 21)).af)
    }

    @Test fun verderBijAndereTv() {
        assertEquals("verder bij 15:00 (tv B)", Ontleden.verderBij(st(900_000, false, "tv B", 1), "tv A"))
        assertEquals("", Ontleden.verderBij(st(900_000, false, "tv A", 1), "tv A"))
        assertEquals("", Ontleden.verderBij(st(900_000, true, "tv B", 1), "tv A"))
    }

    @Test fun vaultIdIsNegatiefEnStabiel() {
        assertTrue(Ontleden.vaultId("dQw4w9WgXcQ") < 0)
        assertEquals(Ontleden.vaultId("abc"), Ontleden.vaultId("abc"))
        assertTrue(Ontleden.vaultId("abc") != Ontleden.vaultId("abd"))
    }

    @Test fun alleenGamekingsPaginasInHetArtikelscherm() {
        assertTrue(Ontleden.isGamekingsUrl("https://www.gamekings.tv/nba-2k27-review/"))
        assertTrue(Ontleden.isGamekingsUrl("https://gamekings.tv/"))
        assertTrue(!Ontleden.isGamekingsUrl("http://www.gamekings.tv/x/"))
        assertTrue(!Ontleden.isGamekingsUrl("https://gamekings.tv.evil.example/"))
        assertTrue(!Ontleden.isGamekingsUrl("intent://x"))
    }

    @Test fun publicatietijdLeesbaar() {
        val zone = java.time.ZoneId.of("Europe/Amsterdam")
        val nu = Ontleden.gmtMs("2026-12-20T11:45:00")
        assertEquals("vandaag 12:32", Ontleden.wanneer(Ontleden.gmtMs("2026-12-20T11:32:05"), nu, zone))
        assertEquals("gisteren 19:05", Ontleden.wanneer(Ontleden.gmtMs("2026-12-19T18:05:00"), nu, zone))
        assertEquals("za 12 dec 10:15", Ontleden.wanneer(Ontleden.gmtMs("2026-12-12T09:15:00"), nu, zone))
        assertEquals("do 16 jan 2025 10:58", Ontleden.wanneer(Ontleden.gmtMs("2025-01-16T09:58:42"), nu, zone))
        assertEquals("", Ontleden.wanneer(Ontleden.gmtMs("kapot"), nu, zone))
    }

    @Test fun gewoneBrowserAgentZonderWebviewMerk() {
        val wv = "Mozilla/5.0 (Linux; Android 12; 77OLED809 Build/STT2.1; wv) AppleWebKit/537.36 (KHTML, like Gecko) Version/4.0 Chrome/131.0.6778.39 Mobile Safari/537.36"
        assertEquals("Mozilla/5.0 (Linux; Android 12; 77OLED809 Build/STT2.1) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.6778.39 Mobile Safari/537.36",
            ArtikelActivity.browserAgent(wv))
    }

    @Test fun konamiTolerant() {
        val k = Konami()
        var t = 0L
        fun reeks(vararg toetsen: Int) = toetsen.map { k.druk(it, t.also { t += 400 }) }
        // arrows before the code (navigating to the top) must not break it
        assertEquals(listOf(false, false, false, false, false, false, false, false, false, false, true), reeks(19, 19, 19, 19, 19, 20, 20, 21, 22, 21, 22))
        // a wrong key in between: start again, and then it works
        assertTrue(reeks(19, 19, 20, 21, 19, 19, 20, 20, 21, 22, 21, 22).last())
        // a long pause halfway starts over
        reeks(19, 19, 20, 20); t += 20_000
        assertTrue(reeks(21, 22, 21, 22).none { it })
    }

    @Test fun artikeltekstInBlokken() {
        val html = """<p>Intro met <strong>vet</strong>.</p><h2>Tussenkop</h2><p><img src="data:x" data-src="https://www.gamekings.tv/a.jpg?x=1&amp;y=2"></p>
            <p>&nbsp;</p><iframe src="https://www.youtube.com/embed/abcdefghijk?rel=0"></iframe><iframe src="https://embed.podcasts.apple.com/x"></iframe>
            <ul><li>punt</li></ul>""".trimIndent()
        assertEquals(listOf(Blok.Alinea("Intro met <strong>vet</strong>."), Blok.Kop("Tussenkop"),
            Blok.Beeld("https://www.gamekings.tv/a.jpg?x=1&y=2"), Blok.Video("abcdefghijk"), Blok.Alinea("• punt")), Artikeltekst.blokken(html))
        assertEquals("evdwl-de-laatste-editie-van-2026", Artikeltekst.slug("https://www.gamekings.tv/videos/evdwl-de-laatste-editie-van-2026/"))
    }
}
