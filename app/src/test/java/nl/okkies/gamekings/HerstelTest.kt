package nl.okkies.gamekings

import org.junit.Assert.*
import org.junit.Test

class HerstelTest {
    @Test fun eerstTestenDanPasVervangen() {
        val wissel = AccountWissel()
        var actief = "bestaand"
        assertTrue(runCatching {
            wissel.voerUit<String>({ throw LoginNodig("Ongeldig") }) { actief = it }
        }.isFailure)
        assertEquals("bestaand",actief)
        assertTrue(runCatching {
            wissel.voerUit({
                wissel.voerUit({ "uitgelogd" }) { actief = it }
                "oude poging"
            }) { actief = it }
        }.isFailure)
        assertEquals("uitgelogd",actief)
        wissel.voerUit({ "nieuw" }) { actief = it }
        assertEquals("nieuw",actief)
    }

    @Test fun pauzeEnStopVeranderenTijdNiet() {
        val a = Ontleden.nieuweStand(null,42,300000,3600000,10)!!
        assertNull(Ontleden.nieuweStand(a,42,300000,3600000,30))
        val b = a.copy(posMs=1500000,tv="B",gezetMs=20)
        val samen = Ontleden.samenvoegen(a,b)
        assertEquals(b,samen)
        assertEquals("B",samen.tv)
        assertNull(Ontleden.nieuweStand(samen,42,1500000,3600000,40))
        val hervat = Ontleden.nieuweStand(samen,42,1505000,3600000,41)!!
        assertEquals("",hervat.tv)
        assertEquals(41L,hervat.gezetMs)
    }

    @Test fun afBlijftAfEnKrijgtEenTijdstip() {
        val a = Stand("gk:5",3600000,3600000,false,"B",20)
        val af = Ontleden.nieuweStand(a,5,3600000,3600000,19)!!
        assertTrue(af.af)
        assertEquals(21L,af.gezetMs)
        assertNull(Ontleden.nieuweStand(af,5,3600000,3600000,25))
        assertTrue(Ontleden.nieuweStand(af,5,1000,3600000,26)!!.af)
    }

    @Test fun startVanafNulIsExpliciet() {
        assertEquals(0L,Ontleden.startSeconden(0L,90000,600000))
        assertEquals(90L,Ontleden.startSeconden(null,90000,600000))
        assertEquals(0L,Ontleden.startSeconden(null,599000,600000))
    }

    @Test fun alleenBruikbareLinks() {
        listOf("", "null", "/login", "https://", "javascript:void(0)", "http://user@example.com", "https://bad host").forEach {
            assertFalse(it,Ontleden.geldigeLink(it))
        }
        assertTrue(Ontleden.geldigeLink("https://example.com/koppel?code=1"))
        assertTrue(Ontleden.geldigeLink("http://tv.local:3460/diag/1"))
    }

    @Test fun blokIsStandaardLogoEnBovenaanKiezer() {
        assertEquals("blok", Iconen.STANDAARD)
        assertEquals("blok", Iconen.IDS.first())
        assertEquals(Triple("blok", ".IcoonBlok", "Huidig logo (2017–nu)"), Iconen.LIJST.first())
        assertTrue("huidig" in Iconen.IDS)
        assertEquals("Huidig logo (2017–nu)", Iconen.naam("blok"))
        assertEquals("Huidig logo (2017–nu)", Iconen.naam("onbekend"))
        assertEquals("G (2016)", Iconen.naam("huidig"))
        assertTrue(Iconen.gestapeld("blok"))
        assertFalse(Iconen.gestapeld("huidig"))
    }
}
