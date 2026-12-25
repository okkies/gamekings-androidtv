# Gamekings for Android TV (unofficial)

*Nederlands: [README.nl.md](README.nl.md)*

Watch [Gamekings](https://www.gamekings.tv), the Dutch games show, on your TV. Browse the episodes with your remote and
play them on the TV itself, including **Premium** with your own account. No casting, no browser.

![Home screen](docs/screenshots/start.jpg)

> **This is an unofficial fan app.** It is not made by, endorsed by or connected to Gamekings. The Gamekings name and
> logos belong to Gamekings. Premium episodes need your own paid Gamekings subscription; the app does not bypass anything.
>
> No money, commission or affiliate fee goes to the maker. Every purchase and every subscription goes straight to Gamekings.

> Heads-up: this app was made 100% with AI, prompted while a cat was being entertained with a cat toy.
> Modern day luddites will not be compensated for any medical complications suffered while using this app.

## What it does

- **Home screen with rows**: Continue watching, New, Premium, and one row for every show that is currently running.
- **Premium in the app itself**, with resume per episode. Free videos are on YouTube and play in the app you choose: the
  YouTube app, another YouTube-capable app, or the official YouTube player inside this app.
- **Podcast**: a row for each show: Einde van de Week Live, Brievenmaandag, Gamekings Daily and Nerd Culture.
- **Search**, and a grid with all episodes of a show.
- **News with Riff**: a cyberpunk news anchor shows the headlines in a speech bubble; OK opens the article on the TV.
- **Your reading counts for Gamekings**: open an article and the app also loads the real gamekings.tv page behind it, so
  Gamekings gets your visit, with or without a login. [How that works](#article-visits)
- **Comments** from gamekings.tv next to the episode. You reply and vote on your phone, with your own login.
- **Your phone as a helper**: scan a QR code to log in, search or change settings.
- **Dutch, English and Japanese** menus. Texts by Gamekings stay in Dutch.
- **Choose the app icon** from logos Gamekings itself used through the years.

| | |
|---|---|
| ![Episode page](docs/screenshots/episode.jpg) | ![News with Riff](docs/screenshots/news.jpg) |
| ![Vault](docs/screenshots/vault.jpg) | ![Settings](docs/screenshots/settings.jpg) |
| ![Podcast](docs/screenshots/podcast.jpg) | ![Help](docs/screenshots/help.jpg) |

## Install

You need a TV or box with **Android TV or Google TV, Android 8 or newer**. Fire TV has not been tested.

### The easy way: with the Downloader app

1. On the TV, open the **Play Store**, search for **Downloader** (by AFTVnews) and install it.
2. Open Downloader once and allow access to files if it asks.
3. Open the TV's **Settings** and search the menus for **Unknown sources** or **Install unknown apps** (often under
   **Apps** → **Security & Restrictions**, or under **Privacy**).
4. Turn **Downloader** on in that list. Some TVs only show it after you unlock the developer options: **Settings** →
   **System** → **About**, then press OK seven times on **Android TV OS build**.
5. Go back to Downloader, open the bar at the top and type this address:
   `github.com/okkies/gamekings-androidtv/releases/latest/download/gamekings-tv.apk`
6. Press **Load** (or **Go**) and wait for the download.
7. Choose **Install**, then **Open**.

It worked when you see the note about the cat, followed by the home screen with episodes.

### With a computer (adb)

1. Download `gamekings-tv.apk` from [Releases](../../releases).
2. On the TV, unlock the developer options (see step 4 above) and turn on **USB debugging** or **Network debugging**.
3. On the computer: `adb connect <ip address of the tv>:5555` and accept the question on the TV.
4. `adb install -r gamekings-tv.apk`

**Check your download (optional):** every release lists the SHA-256 of the APK. Compare it with `sha256sum gamekings-tv.apk`
(Linux), `shasum -a 256 gamekings-tv.apk` (Mac) or `Get-FileHash gamekings-tv.apk` (Windows PowerShell).

**Updating:** install the newer APK over the old one, the same way. Your login and progress stay.

## First start and logging in

Free episodes work without an account. For Premium:

1. On the home screen choose **Instellingen** (Settings) → **Account** → **Gamekings-account**.
2. Choose **Inloggen met je telefoon** (log in with your phone) and scan the QR code within three minutes. Your phone must
   be on the same wifi as the TV.
3. Enter the e-mail address and password you use on gamekings.tv.

You can also type them on the TV with the remote. It worked when Account says **Ingelogd als** with your name.

Want English menus? **Instellingen** → **Taal** → **English**.

## The buttons on your remote

You also find this on the TV: **Instellingen** → **Hulp** (Help).

| Where | Button | What it does |
|---|---|---|
| Home screen | OK | open the episode |
| | hold OK | play right away |
| | ↑ | main menu: Podcast, Vault, Search, News |
| During a video | OK | pause and resume |
| | ← → | skip back and forward |
| | ↑ | control bar, or YouTube's own buttons |
| | ↓ or the subtitle button | read the comments |
| | Back | stop; the app remembers where you were |
| In an article | ↑ ↓ | read |
| | CH+ and CH− | larger and smaller text |
| | ← → and OK | buttons at the bottom |

In another app, such as YouTube, that app's own buttons apply.

**Your phone:** the QR code is under **Instellingen** → **Account** → **Telefoon**, or behind **Telefoon** in Search.

## FAQ

**Do I need Premium?** No. Free videos work without an account. Premium episodes need a Gamekings Premium subscription,
which you buy on [gamekings.tv](https://www.gamekings.tv/get-premium), not in this app.

**Where does my password go?** To gamekings.tv, over https, and nowhere else. The TV stores it encrypted (Android
Keystore). If you log in with your phone, the phone encrypts it before sending it to your TV over your own wifi. The
page itself comes from the TV over plain http, so somebody who can tamper with your wifi could change it. Only do that on
a network you trust.

<a name="article-visits"></a>
**Does the app track me?** The maker does not: the app has no analytics of its own and sends nothing to the maker.
Gamekings does see your visit. When you open a news article, the app also loads the real page of gamekings.tv behind the
reading view, logged in as you, so your visit counts for them. Without a login it loads that page too, as an anonymous
visitor. That page can set cookies and load their statistics, just like in a browser, without showing you their cookie
notice. The app blocks the ad networks on that page, because nobody would see the ads. Its cookies and stored
data are cleared at the next article and when you log out. If you don't want that, read articles on your phone
instead. Apart from that the app talks to gamekings.tv and its
video host, YouTube, Disqus (comments), Twitch (pictures of the presenters) and the Gamekings merch shop.

**Android warns about an unknown app or developer. Is that normal?** Yes, the app is not in the Play Store. Google is also
introducing [developer verification](https://developer.android.com/developer-verification), which can add an extra warning.
Installing with adb keeps working. Only install the APK from this page and compare the SHA-256 if in doubt.

**A video keeps loading.** Go back and start it again; the app then tries another server. Free videos: pick another player
in **Instellingen** → **Afspelen**.

**What is "Vraag het Gamekings"?** An optional extra: ask for an episode in your own words. It is off until you enter your
own Google Gemini key. The photo joke under **Uber nerd** works the same way with your own Cloudflare account. Use
accounts without paid billing; the app cannot check your plan.

**Can another program control the app?** Yes, if you want. **Over deze app** → **Assistent koppelen** turns on a local API
(port 8484, off by default, pairing code on the screen). See [docs/openapi.yaml](docs/openapi.yaml). The phone page uses
the same port, only while you use it: three minutes to scan, then at most half an hour.

**Why does the code mention an index service?** The maker runs a small server at home that adds the complete YouTube
archive, sync between TVs, a LIVE banner, an update check and a YouTube Like button. That server is not public. Without it
those parts are hidden, and Vault shows the newest YouTube videos instead of the whole archive.

**Something is broken.** Open an [issue](../../issues) with your TV model and Android version. **Over deze app** →
**Diagnose bewaren** writes a log to the TV. Passwords and keys are masked in it, but it does contain your TV's local
IP address, so read it before you share it.

## Build it yourself

JDK 17, Gradle and the Android SDK (compileSdk 36):

```
gradle :app:testReleaseUnitTest :app:assembleRelease
```

Without your own key the release build is signed with your debug key. To use your own (PKCS12), set `THUIS_KEYSTORE`,
`THUIS_KEYSTORE_PASSWORD`, `THUIS_KEY_ALIAS` and `THUIS_KEY_PASSWORD`. An APK with another signature cannot be installed
over the one from Releases; remove that one first. `eigenBuild` in the build file belongs to the maker's private build
and does not work here.

How it works, in short: lists come from the public WordPress API of gamekings.tv, Premium plays from the page you are
logged in to, and every button is one action from `Catalogus.kt`. `CatalogusTest` guards that rule. Apart from the
libraries below, no code from other projects was used.

## Licence and credits

**Do whatever you want with it, except with what belongs to Gamekings.**

- Our own code and Riff (a picture generated with AI for this app) are in the public domain: [The Unlicense](LICENSE).
- The Gamekings name, logos and pictures, the episode titles and chapters, and the presenters' details are not ours. They
  stay with Gamekings and their other owners. [NOTICE.md](NOTICE.md) lists the files to replace if you reuse this app.
- Fonts: [League Gothic](app/src/main/assets/licenties/leaguegothic-OFL.txt) and
  [Archivo Narrow](app/src/main/assets/licenties/archivonarrow-OFL.txt), SIL Open Font License 1.1.
- Libraries: AndroidX and Media3 (Apache-2.0), [ZXing core](https://github.com/zxing/zxing) (Apache-2.0),
  [SJCL](https://github.com/bitwiseshiftleft/sjcl) ([licence](app/src/main/assets/koppelen/LICENSE.txt)).
- The selectable icons are logos Gamekings published itself, only resized: the
  [current logo](https://www.gamekings.tv/wp-content/uploads/gamekings.jpg), the
  [2016 G](https://www.gamekings.tv/wp-content/themes/gamekings2016/img/favicons/ms-icon-310x310.png), the
  [2011–2017 logo](https://www.gamekings.tv/wp-content/uploads/gamekings-square-logo.png) and the yellow avatar of their
  YouTube channel.

Are you from Gamekings and would you like something changed? Open an [issue](../../issues).

Changes per version: [CHANGELOG.md](CHANGELOG.md).
