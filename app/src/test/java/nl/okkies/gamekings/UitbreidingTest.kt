package nl.okkies.gamekings
import org.junit.Assert.*
import org.junit.Test
import org.json.JSONObject
import java.io.File

class UitbreidingTest {
    @Test fun spelerZonderAanname() {
        assertNull(spelerKeuze(false,"",false,false))
        assertNull(spelerKeuze(false,"youtube",false,false))
        assertEquals("youtube",spelerKeuze(true,"",false,false))
        assertEquals("in_app",spelerKeuze(false,"in_app",true,false))
        assertEquals("org.example.player",spelerKeuze(false,"org.example.player",true,false))
        assertEquals("youtube",spelerKeuze(false,"org.example.player",true,true))
    }
    @Test fun archiefSelectie() {
        assertTrue(Gegevens.isAflevering(listOf(3,14931)))
        assertTrue(Gegevens.isAflevering(listOf(16089,14543)))
        assertFalse(Gegevens.isAflevering(listOf(1)))
        assertFalse(Gegevens.isAflevering(listOf(16087)))
        val data=JSONObject(File("src/main/assets/afleveringen.json").readText())
        assertTrue(data.length()>0)
        data.keys().forEach { id ->
            assertEquals(setOf("wie","titel","datum","programma","hoofdstukken"),data.getJSONObject(id).keys().asSequence().toSet())
        }
    }
    @Test fun gastenEnTijden() {
        val x=Gegevens.maak("Nerd Culture #288 over Dune en Halo","Dit keer schuiven JJ, Koos en Boris aan. Huey heeft gezelschap van Jasper. Dune en Halo.\n00:00 Intro\n1:02:03 Film")
        assertEquals(5,x.getJSONArray("wie").length())
        assertEquals(3723,x.getJSONArray("hoofdstukken").getJSONArray(1).getInt(0))
        assertEquals(setOf("wie","hoofdstukken"),x.keys().asSequence().toSet())
        assertEquals(0,Gegevens.maak("Live","Vanaf 16:00 uur live\n19:30 uur online").getJSONArray("hoofdstukken").length())
        val y=Gegevens.maak("Nieuws","Vandaag schuift gast Jelle aan bij Koos.")
        assertEquals(2,y.getJSONArray("wie").length())
    }
    @Test fun volgorde() {
        assertEquals(listOf("Premium","Nieuw","Verder kijken","Later kijken","Vault","EvdWL"),
            indeling("""["Premium","Nieuw","Oud"]""","""["EvdWL"]"""))
    }
    @Test fun reacties() {
        val html="""<script type="text/json" id="disqus-threadData">{"response":{"thread":{"posts":1},"posts":[{"id":"7","author":{"name":"A &amp; B"},"message":"<p>Goed &quot;zo&quot;</p>"}]}}</script>"""
        val r=disqus(html).getJSONArray("reacties").getJSONObject(0)
        assertEquals("A & B",r.getString("auteur"))
        assertEquals("Goed \"zo\"",r.getString("tekst"))
    }
    @Test fun bouwArchief() {
        val pad=System.getenv("GK_ARCHIEF") ?: return
        val data=JSONObject()
        File(pad).forEachLine { regel ->
            val o=JSONObject(regel)
            if(o.optString("datum")>="2026-06-01" && Gegevens.isAflevering((0 until o.getJSONArray("cats").length()).map { o.getJSONArray("cats").optInt(it) })) {
                val m=Gegevens.maak(o.getString("titel"),o.optString("tekst"))
                data.put(o.getLong("id").toString(),m.put("titel",o.getString("titel")).put("datum",o.getString("datum")).put("programma",o.getJSONArray("cats")))
            }
        }
        check(data.length()>0)
        File("src/main/assets/afleveringen.json").writeText(data.toString()+"\n")
    }
}
