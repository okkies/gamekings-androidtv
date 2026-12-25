# Gamekings voor Android TV (onofficieel)

*English: [README.md](README.md)*

Kijk [Gamekings](https://www.gamekings.tv) op je tv. Blader met je afstandsbediening door de afleveringen en speel ze af
op de tv zelf, ook **Premium** met je eigen account. Geen casten, geen browser.

![Startscherm](docs/screenshots/start.jpg)

> **Dit is een onofficiële fan-app.** Hij is niet gemaakt door of namens Gamekings en er niet aan verbonden. De naam en
> logo's zijn van Gamekings. Voor Premium heb je je eigen betaalde abonnement nodig; de app omzeilt niets.
>
> Er gaat geen geld, commissie of affiliate naar de maker. Elke aankoop en elk abonnement gaat rechtstreeks naar Gamekings.

> Let op: deze app is voor 100% met AI gemaakt, geprompt terwijl er een kat werd vermaakt met een kattenspeeltje.
> Modern day luddites worden niet vergoed voor medische complicaties die zij oplopen bij het gebruik van deze app.

## Wat hij doet

- **Startscherm met rijen**: Verder kijken, Nieuw, Premium, en een rij voor elk programma dat nu loopt.
- **Premium in de app zelf**; hij onthoudt per aflevering waar je was. Gratis video's staan op YouTube en spelen in de app
  die jij kiest: de YouTube-app, een andere app die YouTube-links opent, of de officiële YouTube-speler in deze app.
- **Podcast**: een rij per show: Einde van de Week Live, Brievenmaandag, Gamekings Daily en Nerd Culture.
- **Zoeken**, en een overzicht met alle afleveringen van een programma.
- **Nieuws met Riff**: een cyberpunk-nieuwslezer toont de koppen in een tekstballon; OK opent het artikel op de tv.
- **Jouw bezoek telt mee voor Gamekings**: open je een artikel, dan laadt de app daarachter ook de echte pagina van
  gamekings.tv. Zo krijgt Gamekings je bezoek, met of zonder login. [Hoe dat werkt](#artikelbezoek)
- **Reacties** van gamekings.tv bij de aflevering. Reageren en stemmen doe je op je telefoon, met je eigen login.
- **Je telefoon als hulpje**: scan een QR-code om in te loggen, te zoeken of instellingen te wijzigen.
- **Nederlands, Engels en Japans** in de menu's. Teksten van Gamekings blijven Nederlands.
- **Kies het app-icoon** uit logo's die Gamekings door de jaren zelf gebruikte.

| | |
|---|---|
| ![Afleveringspagina](docs/screenshots/episode.jpg) | ![Nieuws met Riff](docs/screenshots/news.jpg) |
| ![Vault](docs/screenshots/vault.jpg) | ![Instellingen](docs/screenshots/settings.jpg) |
| ![Podcast](docs/screenshots/podcast.jpg) | ![Hulp](docs/screenshots/help.jpg) |

## Installeren

Je hebt een tv of kastje nodig met **Android TV of Google TV, Android 8 of nieuwer**. Fire TV is niet getest.

### Makkelijk: met de app Downloader

1. Open op de tv de **Play Store**, zoek **Downloader** (van AFTVnews) en installeer hem.
2. Open Downloader een keer en sta toegang tot bestanden toe als hij erom vraagt.
3. Open de **Instellingen** van de tv en zoek **Onbekende bronnen** of **Onbekende apps installeren** (vaak onder
   **Apps** → **Beveiliging en beperkingen**, of onder **Privacy**).
4. Zet **Downloader** in die lijst aan. Sommige tv's tonen dit pas als je de ontwikkelaarsopties aanzet: **Instellingen** →
   **Systeem** → **Over**, en druk dan zeven keer op OK bij **OS-build van Android TV**.
5. Ga terug naar Downloader, open de balk bovenaan en typ dit adres:
   `github.com/okkies/gamekings-androidtv/releases/latest/download/gamekings-tv.apk`
6. Druk op **Load** (of **Go**) en wacht tot hij klaar is.
7. Kies **Installeren** en daarna **Openen**.

Het is gelukt als je de melding over de kat ziet, en daarna het startscherm met afleveringen.

### Met een computer (adb)

1. Download `gamekings-tv.apk` bij [Releases](../../releases).
2. Zet op de tv de ontwikkelaarsopties aan (zie stap 4 hierboven) en daarin **USB-foutopsporing** of
   **Netwerkfoutopsporing**.
3. Op de computer: `adb connect <ip-adres van de tv>:5555`, en accepteer de vraag op de tv.
4. `adb install -r gamekings-tv.apk`

**Je download controleren (mag, hoeft niet):** bij elke release staat de SHA-256 van de APK. Vergelijk die met
`sha256sum gamekings-tv.apk` (Linux), `shasum -a 256 gamekings-tv.apk` (Mac) of `Get-FileHash gamekings-tv.apk`
(Windows PowerShell).

**Bijwerken:** installeer de nieuwere APK op dezelfde manier over de oude heen. Je login en kijkstand blijven staan.

## Eerste keer openen en inloggen

Gratis afleveringen werken zonder account. Voor Premium:

1. Kies op het startscherm **Instellingen** → **Account** → **Gamekings-account**.
2. Kies **Inloggen met je telefoon** en scan de QR-code binnen drie minuten. Je telefoon moet op dezelfde wifi zitten als
   de tv.
3. Vul het e-mailadres en wachtwoord in dat je op gamekings.tv gebruikt.

Typen op de tv met de afstandsbediening kan ook. Het is gelukt als er bij Account **Ingelogd als** met je naam staat.

## De knoppen van je afstandsbediening

Dit staat ook op de tv: **Instellingen** → **Hulp**.

| Waar | Knop | Wat hij doet |
|---|---|---|
| Startscherm | OK | aflevering openen |
| | OK vasthouden | meteen afspelen |
| | ↑ | hoofdmenu: Podcast, Vault, Zoeken, Nieuws |
| Tijdens een video | OK | pauze en verder |
| | ← → | terug en vooruit spoelen |
| | ↑ | bedieningsbalk, of de knoppen van YouTube |
| | ↓ of de ondertitelknop | reacties lezen |
| | Terug | stoppen; de app onthoudt waar je was |
| In een artikel | ↑ ↓ | lezen |
| | P+ en P− | tekst groter en kleiner |
| | ← → en OK | knoppen onderaan |

In een andere app, zoals YouTube, gelden de knoppen van die app.

**Je telefoon:** de QR-code vind je bij **Instellingen** → **Account** → **Telefoon**, of achter **Telefoon** bij Zoeken.

## Veelgestelde vragen

**Heb ik Premium nodig?** Nee. Gratis video's werken zonder account. Voor Premium-afleveringen heb je een abonnement nodig,
dat je afsluit op [gamekings.tv](https://www.gamekings.tv/get-premium) en niet in deze app.

**Waar gaat mijn wachtwoord heen?** Naar gamekings.tv, via https, en verder nergens. De tv bewaart het versleuteld (Android
Keystore). Log je in met je telefoon, dan versleutelt de telefoon het voordat het over je eigen wifi naar de tv gaat. De pagina zelf
komt van de tv over gewoon http, dus iemand die met je wifi kan knoeien zou hem kunnen aanpassen. Doe dit alleen op een
netwerk dat je vertrouwt.

<a name="artikelbezoek"></a>
**Volgt de app mij?** De maker niet: de app heeft zelf geen analytics en stuurt niets naar de maker. Gamekings ziet je
bezoek wel. Open je een nieuwsartikel, dan laadt de app achter de leesweergave ook de echte pagina van gamekings.tv,
ingelogd als jij, zodat je bezoek bij hen meetelt. Ben je niet ingelogd, dan laadt hij die pagina ook, als anonieme
bezoeker. Die pagina kan net als in een browser cookies plaatsen en hun statistieken laden, zonder dat je hun
cookiemelding ziet. De app blokkeert de advertentienetwerken op die pagina, omdat niemand de advertenties daar zou zien. De cookies en
opgeslagen gegevens van die pagina worden gewist bij het volgende artikel en als je uitlogt. Wil je dat niet, lees
artikelen dan op je telefoon. Verder praat de app met gamekings.tv en
hun videohost, YouTube, Disqus (reacties), Twitch (foto's van de presentatoren) en de merchshop van Gamekings.

**Android waarschuwt voor een onbekende app of ontwikkelaar. Klopt dat?** Ja, de app staat niet in de Play Store. Google
voert ook [verificatie van ontwikkelaars](https://developer.android.com/developer-verification) in, en dat kan een extra
waarschuwing geven. Installeren met adb blijft werken. Haal de APK alleen van deze pagina en vergelijk bij twijfel de SHA-256.

**Een video blijft laden.** Ga terug en start hem opnieuw; de app probeert dan een andere server. Bij gratis video's: kies
een andere speler bij **Instellingen** → **Afspelen**.

**Wat is "Vraag het Gamekings"?** Een extraatje: vraag in gewone taal om een aflevering. Het staat uit tot je je eigen
Google Gemini-sleutel invoert. De fotograp onder **Uber nerd** werkt net zo, met je eigen Cloudflare-account. Gebruik
accounts zonder betaalde facturering; de app kan je abonnement niet controleren.

**Kan een ander programma de app bedienen?** Ja, als je dat wilt. **Over deze app** → **Assistent koppelen** zet een lokale
API aan (poort 8484, standaard uit, koppelcode op het scherm). Zie [docs/openapi.yaml](docs/openapi.yaml). De telefoonpagina
gebruikt dezelfde poort, alleen zolang je hem nodig hebt: drie minuten om te scannen, daarna hooguit een half uur.

**Waarom staat er een index-dienst in de code?** De maker heeft thuis een kleine server die het hele YouTube-archief, sync
tussen tv's, een LIVE-banner, een updatecontrole en een Like-knop voor YouTube toevoegt. Die server is niet openbaar.
Zonder die server zijn die onderdelen verborgen, en toont Vault de nieuwste YouTube-video's in plaats van het hele archief.

**Er werkt iets niet.** Maak een [issue](../../issues) met het model van je tv en de Android-versie. **Over deze app** →
**Diagnose bewaren** zet een logboek op de tv. Wachtwoorden en sleutels zijn daarin gemaskeerd, maar het lokale
IP-adres van je tv staat er wel in. Lees het dus na voordat je het deelt.

## Zelf bouwen, licentie en bronnen

**Doe ermee wat je wilt, behalve met wat van Gamekings is.**

Onze eigen code en Riff (een met AI gemaakt plaatje voor deze app) zijn van iedereen: [The Unlicense](LICENSE). De naam,
logo's en beelden van Gamekings, de afleveringstitels en hoofdstukken en de gegevens van de presentatoren zijn niet van
ons. Die blijven van Gamekings en de andere rechthebbenden. In [NOTICE.md](NOTICE.md#nederlands) staat welke bestanden je
moet vervangen als je de app hergebruikt.

Lettertypen en bibliotheken houden hun eigen licentie; ook die staan in NOTICE.md. De kiesbare iconen zijn logo's die
Gamekings zelf gebruikte, met de bronnen in [README.md](README.md#licence-and-credits).

Zelf bouwen: zie [README.md](README.md#build-it-yourself). Wat er per versie veranderde: [CHANGELOG.md](CHANGELOG.md).

Ben je van Gamekings en wil je iets anders? Maak een [issue](../../issues).
