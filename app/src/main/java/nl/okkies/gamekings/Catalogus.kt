package nl.okkies.gamekings

/**
 * De actielijst: every button, switch and setting in the app calls one of these actions, and the
 * local API / MCP offers exactly this list (name, parameters, description). Pure data, so the JVM unit tests can
 * check that every UI element points to an action and every action is implemented (see CatalogusTest).
 *
 * Adding a button = add an action here, implement it in [Uitvoer.voer], and create the button with
 * `actieKnop("<naam>")` or the setting with an [Instelling] row. A plain setOnClickListener fails the test.
 */
data class Param(
    val naam: String,
    val soort: String,                 // tekst | getal | aan_uit | keuze
    val beschrijving: String,
    val keuzes: List<String> = emptyList(),
    val nodig: Boolean = true,
)

data class ActieDef(val naam: String, val beschrijving: String, val params: List<Param> = emptyList(), val leest: Boolean = false)

object Catalogus {
    private fun p(naam: String, soort: String, beschrijving: String, keuzes: List<String> = emptyList(), nodig: Boolean = true) =
        Param(naam, soort, beschrijving, keuzes, nodig)

    val SCHERMEN = listOf("start", "podcast", "vault", "zoeken", "instellingen", "steun", "account", "nieuws")
    val SPELERS_VAST = listOf("youtube", "in_app")      // plus every installed app package that opens a YouTube link
    val SPOELSTAPPEN = listOf("10", "15", "30")

    val ALLE: List<ActieDef> = listOf(
        ActieDef("sleutel_openen", "Koppel of verwijder een eigen sleutel op de tv.", listOf(p("dienst","keuze","dienst",listOf("gemini","merch")))),
        ActieDef("sleutel_wissen", "Bevestig het wissen op de tv."),
        ActieDef("zet_vragen", "Vragen met Gemini toestaan.", listOf(p("aan","aan_uit","aan of uit"))),
        ActieDef("zet_merch", "Een merchfoto laten maken.", listOf(p("aan","aan_uit","aan of uit"))),
        ActieDef("vraag_openen", "Vraag het Gamekings openen."),
        ActieDef("vraag_stellen", "Verwerk de ingevoerde vraag."),
        ActieDef("vraag_spreken", "Open spraakinvoer."),
        ActieDef("ongedaan", "Maak de laatste vraag ongedaan."),
        ActieDef("merch_foto", "Maak een foto van het getoonde artikel."),
        // Reading (also for an AI assistant through the API/MCP)
        ActieDef("status", "Wat er nu speelt: item, titel, positie en duur in ms, of het speelt.", leest = true),
        ActieDef("zoek_resultaten", "Zoek afleveringen en Vault-video's; geeft items terug zonder het scherm te wisselen.",
            listOf(p("q", "tekst", "zoekwoorden"), p("bron", "keuze", "waar zoeken", listOf("alle", "site", "vault"), nodig = false)), leest = true),
        ActieDef("vault_lijst", "Nieuwste Vault-video's, of één reeks.", listOf(p("reeks", "tekst", "naam van de reeks", nodig = false)), leest = true),
        ActieDef("kijkstand", "Waar je gebleven was, per item (ook van andere tv's).", leest = true),
        ActieDef("live_status", "Is Gamekings nu live, en met welke stream.", leest = true),
        ActieDef("instellingen_lijst", "Alle instellingen met hun huidige waarde.", leest = true),

        // Navigation
        ActieDef("open_scherm", "Open een scherm van de app.", listOf(p("scherm", "keuze", "welk scherm", SCHERMEN))),
        ActieDef("zoek", "Open Zoeken met deze zoekwoorden.", listOf(p("q", "tekst", "zoekwoorden"))),
        ActieDef("open_alles", "Open het rooster van één programma of de hele lijst.",
            listOf(p("categorie", "getal", "WordPress-categorie (3 = alle video's, 14543 = Premium)"), p("titel", "tekst", "kop", nodig = false))),
        ActieDef("open_reeks", "Open een Vault-reeks.", listOf(p("reeks", "tekst", "naam van de reeks"))),
        ActieDef("terug", "Eén scherm terug, zoals de terugknop."),

        // Playback
        ActieDef("reactie_telefoon","Toon een QR naast de video."),
        ActieDef("voorbeeld","Kies een voorbeeldvraag.",listOf(p("q","tekst","vraag"))),
        ActieDef("telefoon","Open de telefoonpagina.",listOf(p("plek","tekst","sectie"))),
        ActieDef("aflevering_keuze","Bedien de geopende aflevering.",listOf(p("keuze","tekst","bekeken, later, vorige, volgende, eerder"))),
        ActieDef("maker_tonen","Toon het kanaal van een maker.",listOf(p("nr","getal","kaartnummer"))),
        ActieDef("sponsor_tonen","Klap de sponsorregel open of dicht."),
        ActieDef("speel", "Speel een item af (aflevering of Vault-video); premium zonder login toont eerst Geen account.",
            listOf(p("item", "tekst", "gk:<post-id> of yt:<video-id>"),p("start","getal","Start in seconden",nodig=false), p("titel", "tekst", "titel", nodig = false))),
        ActieDef("pauze", "Pauzeer wat er speelt."),
        ActieDef("verder", "Speel verder na een pauze."),
        ActieDef("speel_pauze", "Wissel tussen spelen en pauze (OK op de afstandsbediening)."),
        ActieDef("stop", "Stop met kijken; de positie blijft bewaard."),
        ActieDef("spoel", "Spoel vooruit (positief) of terug (negatief).", listOf(p("ms", "getal", "aantal milliseconden"))),
        ActieDef("ga_naar", "Spring naar een plek in de aflevering.", listOf(p("ms", "getal", "positie in milliseconden"))),
        ActieDef("volgende", "Speel de volgende aflevering in de rij."),
        ActieDef("live_kijken", "Open de livestream met de gekozen speler."),

        // After an episode, comments
        ActieDef("reacties_tonen", "Toon de reacties van gamekings.tv bij een aflevering.", listOf(p("item", "tekst", "gk:<post-id>"))),
        ActieDef("aanbevelen", "Beveel de aflevering aan in Disqus (één tik, nooit vanzelf).", listOf(p("item", "tekst", "gk:<post-id>"))),
        ActieDef("reactie_omhoog", "Stem een reactie omhoog in Disqus.", listOf(p("reactie", "tekst", "Disqus-reactie-id"))),
        ActieDef("disqus_koppelen", "Toon de QR om je Disqus-account eenmalig te koppelen."),

        // Account and support
        ActieDef("inloggen_openen", "Open het inlogscherm (formulier); met item start die aflevering na een geslaagde login.",
            listOf(p("item", "tekst", "gk:<post-id>", nodig = false))),
        ActieDef("inloggen", "Sla de Gamekings-login op en test hem; met item start die aflevering daarna.",
            listOf(p("gebruiker", "tekst", "e-mail of gebruikersnaam"), p("wachtwoord", "tekst", "wachtwoord"), p("item", "tekst", "gk:<post-id>", nodig = false))),
        ActieDef("uitloggen", "Wis de Gamekings-login op deze tv."),
        ActieDef("geen_account", "Toon de QR naar Gamekings Premium (aanmelden op je telefoon)."),
        ActieDef("steun_openen", "Open Steun Gamekings (Premium en merch via QR)."),
        ActieDef("nieuwslezer_openen", "Open de pixel-nieuwslezer: de nieuwste nieuwskoppen van gamekings.tv in tekstballonnen."),
        ActieDef("nieuws_volgende", "Volgende nieuwskop in de nieuwslezer."),
        ActieDef("nieuws_vorige", "Vorige nieuwskop in de nieuwslezer."),
        ActieDef("nieuws_lezen", "Open het nieuwsbericht dat de nieuwslezer nu toont, in de leesweergave van de app."),
        ActieDef("artikel_video", "Speel de video van het open artikel af in de eigen speler (Vault-video's in de gekozen speler).",
            listOf(p("yt", "tekst", "YouTube-id van een video in de tekst; leeg = de video van het artikel zelf", nodig = false))),
        ActieDef("artikel_links","Open de koppelingen uit het artikel."),
        ActieDef("artikel_qr", "Toon in het artikelscherm de QR om het artikel op je telefoon te lezen."),

        // Settings (each switch/choice has its own action)
        ActieDef("menu_openen","Open een sectie of lijst.",listOf(p("menu","tekst","naam"))),
        ActieDef("zet_taal","Kies taal.",listOf(p("taal","keuze","taal",listOf("nl","en","ja")))),
        ActieDef("zet_blip","Geluid bij Riffs antwoord.",listOf(p("aan","aan_uit","aan of uit"))),
        ActieDef("zet_rijen","Wijzig een rij of herstel de standaard.",listOf(p("rij","tekst","naam"),p("bewerking","keuze","wijziging",listOf("aan","uit","omhoog","omlaag","herstel")))),
        ActieDef("zet_speler", "Met welke app Vault- en YouTube-video's spelen.",
            listOf(p("speler", "keuze", "youtube, in_app of een app-pakketnaam", SPELERS_VAST))),
        ActieDef("grap_tonen", "Toon de disclaimer (eerste keer openen)."),
        ActieDef("grap_gezien", "Markeer de disclaimer als gezien (knop Prima); hij komt niet meer vanzelf."),
        ActieDef("speler_kiezen", "Open de keuze met welke app YouTube-video's spelen."),
        ActieDef("icoon_kiezen", "Open de keuze voor het app-icoon."),
        ActieDef("zet_volgende_auto", "Volgende aflevering automatisch starten (na 10 s aftellen).", listOf(p("aan", "aan_uit", "aan of uit"))),
        ActieDef("zet_artikel_zoom", "Tekstgrootte van nieuwsartikels op de tv, in procent (80–220).", listOf(p("procent", "getal", "80 tot 220"))),
        ActieDef("zet_spoelstap", "Spoelstap links/rechts in seconden.", listOf(p("seconden", "keuze", "stap", SPOELSTAPPEN))),
        ActieDef("zet_sync", "Kijkstand gelijk houden met de andere tv's.", listOf(p("aan", "aan_uit", "aan of uit"))),
        ActieDef("zet_live_melding", "LIVE-banner tonen als Gamekings live is.", listOf(p("aan", "aan_uit", "aan of uit"))),
        ActieDef("zet_live_bron", "Waar je de livestream kijkt.", listOf(p("bron", "keuze", "youtube of twitch", listOf("youtube", "twitch")))),
        ActieDef("zet_auto_update", "Automatisch op updates letten (hooguit één keer per dag).", listOf(p("aan", "aan_uit", "aan of uit"))),
        ActieDef("zet_icoon", "Kies het app-icoon (huidig of een oud Gamekings-logo).", listOf(p("icoon", "keuze", "icoon-id", Iconen.IDS))),
        ActieDef("youtube_extern","Open de video in YouTube als de interne speler niet laadt."),
        ActieDef("youtube_like","Like of haal like weg bij een Vault-video op YouTube.", listOf(p("video","tekst","YouTube video-id"))),
        ActieDef("youtube_login_opnieuw","Vraag een nieuwe YouTube-koppelcode aan."),
        ActieDef("zet_vault_rijen", "Vault-rij op het startscherm tonen.", listOf(p("aan", "aan_uit", "aan of uit"))),

        // Maintenance
        ActieDef("update_controleren", "Kijk nu of er een nieuwe versie is."),
        ActieDef("update_installeren", "Download de nieuwe versie en open de vraag Installeren."),
        ActieDef("diagnose_delen", "Maak een diagnose (logboek, versie, tv, netwerk; geheimen gemaskeerd) en toon de QR."),
        ActieDef("diagnose_bewaren", "Bewaar de diagnose als bestand op de tv."),
        ActieDef("kijkstand_nu_syncen", "Haal en stuur de kijkstand nu."),
        ActieDef("ai_koppelcode", "Zet de lokale API aan en toon een koppelcode voor je AI-assistent."),
        ActieDef("ai_ontkoppelen", "Zet de lokale API uit en vergeet alle koppelingen."),
    )

    val NAMEN: Set<String> = ALLE.map { it.naam }.toSet()

    fun def(naam: String): ActieDef? = ALLE.firstOrNull { it.naam == naam }
}

/**
 * One settings row: shown in Instellingen, changed only through its action. [waarde] reads the current value for
 * the list and for `instellingen_lijst`.
 */
data class Instelling(val sectie: String, val titel: String, val uitleg: String, val actie: String, val sleutel: String)

object InstellingenTabel {
    val RIJEN = listOf(
        Instelling("Vraag het Gamekings","Vragen toestaan","Gemini","zet_vragen","vragen"),
        Instelling("Taal","Taal","Nederlands, English, Kengo","zet_taal","taal"),
        Instelling("Vraag het Gamekings","Riff-geluid","Tikgeluid bij tekst","zet_blip","blip"),
        Instelling("Startscherm","Rijen","Zichtbaarheid en volgorde","zet_rijen","rijen"),
        Instelling("Uber nerd","Merchfoto’s toestaan","Cloudflare","zet_merch","merch"),
        Instelling("Afspelen", Spelers.TITEL, "YouTube-app, een andere app of in de app", "zet_speler", "speler"),
        Instelling("Afspelen", "Volgende aflevering", "Start na 10 s aftellen; terug = stoppen", "zet_volgende_auto", "volgende_auto"),
        Instelling("Afspelen", "Spoelstap links/rechts", "In seconden", "zet_spoelstap", "spoelstap"),
        Instelling("Startscherm", "Vault-rij op het startscherm", "Nieuwste Vault-video's onder Premium", "zet_vault_rijen", "vault_rijen"),
        Instelling("Startscherm", "LIVE-banner", "Bovenaan als Gamekings live is", "zet_live_melding", "live_melding"),
        Instelling("Startscherm", "Tekstgrootte nieuws", "Artikelen op de tv; ook met P+/P− tijdens het lezen", "zet_artikel_zoom", "artikel_zoom"),
        Instelling("Startscherm", "Live kijken via", "YouTube of Twitch", "zet_live_bron", "live_bron"),
        Instelling("Kijkstand en sync", "Kijkstand op alle tv's", "De laatste wijziging telt, ook bij Niet bekeken", "zet_sync", "sync"),
        Instelling("Updates", "Automatisch bijwerken", "Zoekt één keer per dag, als je de app opent", "zet_auto_update", "auto_update"),
        Instelling("Over deze app", "App-icoon", "Huidig of een oud Gamekings-logo", "zet_icoon", "icoon"),
    )
}
