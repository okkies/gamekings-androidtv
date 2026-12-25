package nl.okkies.gamekings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * The design rule of the app: one action list. Every button and setting calls an action from
 * [Catalogus], the local API offers exactly that list, and this test fails when something slips past it.
 */
class CatalogusTest {
    private val bron = generateSequence(File("").absoluteFile) { it.parentFile }
        .map { File(it, "app/src/main/java/nl/okkies/gamekings") }.first { it.isDirectory }
    private val bestanden = bron.listFiles { f -> f.extension == "kt" }!!.associate { it.name to it.readText() }
    private val repo = bron.parentFile.parentFile.parentFile.parentFile.parentFile.parentFile.parentFile

    @Test fun namenUniekEnSnakeCase() {
        val namen = Catalogus.ALLE.map { it.naam }
        assertEquals(namen.size, namen.toSet().size)
        namen.forEach { assertTrue(it, Regex("[a-z][a-z_]*").matches(it)) }
    }

    @Test fun klikkenAlleenViaActieKnop() {
        // The only click listeners: actieKnop (Schermen.kt) and the tile adapter (a tile = action "speel").
        val toegestaan = setOf("Schermen.kt", "Tegels.kt")
        bestanden.filterKeys { it !in toegestaan }.forEach { (naam, tekst) ->
            assertFalse("$naam zet zelf een klik; gebruik actieKnop", Regex("""setOnClickListener\s*[({]""").containsMatchIn(tekst))
        }
    }

    @Test fun elkeKnopNoemtEenBestaandeActie() {
        val knop = Regex("""actieKnop\(\s*[^,]+,\s*"([a-z_]+)"""")
        val gevonden = bestanden.values.flatMap { t -> knop.findAll(t).map { it.groupValues[1] } }.toSet()
        assertTrue("geen actieknoppen gevonden?", gevonden.size > 20)
        gevonden.forEach { assertTrue("knop roept onbekende actie '$it' aan", it in Catalogus.NAMEN) }
    }

    @Test fun elkeInstellingHeeftEenActie() {
        InstellingenTabel.RIJEN.forEach { r ->
            assertTrue("instelling ${r.sleutel} zonder actie", r.actie in Catalogus.NAMEN)
            assertTrue("${r.actie} is geen zet-actie", r.actie.startsWith("zet_"))
        }
        // Every field of Voorkeuren that the user can change is in the table (meta fields excluded).
        val meta = setOf("spelerGevraagd", "laatsteUpdateCheck", "laatsteSync", "grapGezien")
        val velden = Regex("""var (\w+)\s*:""").findAll(bestanden.getValue("Index.kt").substringAfter("class Voorkeuren").substringBefore("\n}\n"))
            .map { it.groupValues[1] }.filter { it !in meta }.toSet()
        val inTabel = InstellingenTabel.RIJEN.map { it.sleutel.replace(Regex("_(\\w)")) { m -> m.groupValues[1].uppercase() } }.toSet()
        assertEquals("instellingen zonder rij in InstellingenTabel", emptySet<String>(), velden - inTabel)
    }

    @Test fun elkeActieWordtUitgevoerd() {
        val uitvoer = bestanden.getValue("Uitvoer.kt")
        // Top-level branches of the `when (naam)` in Uitvoer.voer: exactly 12 spaces (nested whens go deeper).
        val takken = Regex("""^ {12}"([a-z_]+)" ->""", RegexOption.MULTILINE).findAll(uitvoer).map { it.groupValues[1] }.toSet()
        assertEquals("acties zonder tak in Uitvoer.voer", emptySet<String>(), Catalogus.NAMEN.toSet() - takken)
        assertEquals("takken in Uitvoer die niet in de Catalogus staan", emptySet<String>(), takken - Catalogus.NAMEN.toSet())
    }

    @Test fun openApiLooptGelijk() {
        val bestand = File(repo, if (BuildConfig.EIGEN_BUILD) "app/src/eigen/openapi.yaml" else "docs/openapi.yaml")
        val nieuw = OpenApi.yaml()
        if (System.getenv("GK_SCHRIJF_OPENAPI") == "1") bestand.writeText(nieuw)
        assertEquals("docs/openapi.yaml loopt achter; draai de test met GK_SCHRIJF_OPENAPI=1", nieuw, bestand.takeIf { it.exists() }?.readText())
    }
}

/** docs/openapi.yaml, generated from the Catalogus so API and buttons cannot drift apart. */
object OpenApi {
    private fun q(s: String) = "\"" + s.replace("\\", "\\\\").replace("\"", "\\\"") + "\""

    fun yaml(): String = buildString {
        appendLine("# Generated from Catalogus.kt by CatalogusTest (GK_SCHRIJF_OPENAPI=1). Do not edit by hand.")
        appendLine("openapi: 3.0.3")
        appendLine("info:")
        appendLine("  title: Gamekings TV local API")
        appendLine("  version: \"${BuildConfig.VERSION_NAME}\"")
        appendLine("  description: ${q("LAN only, off until paired. POST /koppel with the code shown on the tv gives a token; every other call needs Authorization: Bearer <token>. Each action is exactly one button or setting in the app.")}")
        appendLine("servers:")
        appendLine("  - url: http://{tv}:${LokaleApi.POORT}")
        appendLine("    variables:")
        appendLine("      tv: { default: tv.local, description: IP address of the tv }")
        appendLine("components:")
        appendLine("  securitySchemes:")
        appendLine("    token: { type: http, scheme: bearer }")
        appendLine("security:")
        appendLine("  - token: []")
        appendLine("paths:")
        appendLine("  /gezond:")
        appendLine("    get: { summary: Health and version, security: [], responses: { '200': { description: ok } } }")
        appendLine("  /koppel:")
        appendLine("    post:")
        appendLine("      summary: Pair with the 6-digit code from Instellingen → AI-koppeling")
        appendLine("      security: []")
        appendLine("      requestBody: { content: { application/json: { schema: { type: object, properties: { code: { type: string } }, required: [code] } } } }")
        appendLine("      responses: { '200': { description: token }, '401': { description: wrong or expired code } }")
        appendLine("  /acties:")
        appendLine("    get: { summary: The action list with parameters, responses: { '200': { description: ok } } }")
        appendLine("  /bedien:")
        appendLine("    post: { summary: Run one action as {actie, parameters}, the shape the index MCP sends, responses: { '200': { description: ok } } }")
        appendLine("  /status:")
        appendLine("    get: { summary: Same as action status, responses: { '200': { description: ok } } }")
        Catalogus.ALLE.forEach { a ->
            appendLine("  /actie/${a.naam}:")
            appendLine("    post:")
            appendLine("      operationId: ${a.naam}")
            appendLine("      summary: ${q(a.beschrijving)}")
            if (a.params.isNotEmpty()) {
                appendLine("      requestBody:")
                appendLine("        content:")
                appendLine("          application/json:")
                appendLine("            schema:")
                appendLine("              type: object")
                appendLine("              properties:")
                a.params.forEach { p ->
                    append("                ${p.naam}: { type: string, description: ${q(p.beschrijving + " (" + p.soort + ")")}")
                    if (p.keuzes.isNotEmpty()) append(", enum: [${p.keuzes.joinToString(", ") { q(it) }}]")
                    appendLine(" }")
                }
                val nodig = a.params.filter { it.nodig }.map { it.naam }
                if (nodig.isNotEmpty()) appendLine("              required: [${nodig.joinToString(", ")}]")
            }
            appendLine("      responses: { '200': { description: ok }, '400': { description: error with reason } }")
        }
    }
}
