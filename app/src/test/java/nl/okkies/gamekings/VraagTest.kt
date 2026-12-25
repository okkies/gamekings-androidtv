package nl.okkies.gamekings

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class VraagTest {
    private fun lees(actie:String, waarde:String) = VraagPlan.lees(
        JSONObject().put("actie",actie).put("waarde",waarde), { "10" }) {
        JSONArray("""[{"item":"gk:1","datum":1,"titel":"oud"},{"item":"gk:2","datum":20,"titel":"nieuw"}]""")
    }
    @Test fun beschrijving() {
        val (doe, terug) = lees("zoek","games in Japan")
        assertEquals(Opdracht("zoek",mapOf("q" to "games in Japan")),doe)
        assertEquals("terug",terug.naam)
    }
    @Test fun nieuwste() {
        val (doe, terug) = lees("speel","Brievenmaandag")
        assertEquals("speel",doe.naam)
        assertEquals("gk:2",doe.args["item"])
        assertEquals("terug",terug.naam)
    }
    @Test fun instellingEnHerstel() {
        val (doe, terug) = lees("zet_spoelstap","30")
        assertEquals("30",doe.args["seconden"])
        assertEquals(Opdracht("zet_spoelstap",mapOf("seconden" to "10")),terug)
        assertTrue(runCatching { lees("zet_spoelstap","-10") }.isFailure)
        assertTrue(runCatching { lees("update_installeren","ja") }.isFailure)
        assertTrue(runCatching { lees("zet_merch","aan") }.isFailure)
    }
    @Test fun zonderIndexGeenIndexInstellingen() {
        val q = JSONObject().put("actie","zet_sync").put("waarde","aan")
        assertTrue(runCatching { VraagPlan.lees(q,{ "uit" }) { JSONArray() } }.isSuccess)
        assertTrue(runCatching { VraagPlan.lees(q,{ "uit" },false) { JSONArray() } }.isFailure)
        assertFalse("zet_sync" in VraagPlan.prompt("test",false) || "zet_auto_update" in VraagPlan.prompt("test",false))
        assertTrue("zet_spoelstap" in VraagPlan.prompt("test",false))
    }
    @Test fun koppelcodeStoptNaVijfFouten() {
        var nu = 0L
        val k = Koppelcode { nu }
        assertFalse(k.wissel(""))
        val goed = k.nieuw(); assertTrue(k.wissel(goed)); assertFalse(k.wissel(goed))
        val c = k.nieuw(); repeat(5) { assertFalse(k.wissel("fout")) }; assertFalse(k.wissel(c))
        val oud = k.nieuw(); nu = 10 * 60_000L + 1; assertFalse(k.wissel(oud))
    }
    @Test fun zonderSleutelGeenTransport() {
        var oproepen = 0
        for ((aan,key) in listOf(true to null,true to "",false to "test",false to null))
            assertTrue(runCatching { VraagPlan.metSleutel(aan,key) { oproepen++ } }.isFailure)
        assertEquals(0,oproepen)
        VraagPlan.metSleutel(true,"test") { oproepen++ }
        assertEquals(1,oproepen)
    }
}
