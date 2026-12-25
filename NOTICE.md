# What is free, and what is not

*Nederlandse versie: [onderaan](#nederlands).*

## Free: do whatever you want

Everything the maker of this app made is released into the public domain under [The Unlicense](LICENSE): the code, the
texts and Riff, the news anchor (`app/src/main/assets/nieuwslezer/riff/`). No credit needed.

## Not ours, so not ours to give away

The items below belong to Gamekings or to other owners. The Unlicense does **not** cover them. They keep their own
copyright and trademarks. Do you reuse this app for something else? Replace or remove them.

| What | Where |
|---|---|
| The name Gamekings | throughout the app, such as `android:label` in `app/src/main/AndroidManifest.xml` and the texts in the code |
| Logos and everything based on them: icons, the icons you can choose, banners and headers | `icoon*` in `app/src/main/res/mipmap-*/`, `banner*` and `kop_*` in `app/src/main/res/drawable-*/`, `app/src/main/res/drawable/woordmerk.xml` |
| Pictures and titles in the screenshots | `docs/screenshots/` |
| Episode titles and chapters | `app/src/main/assets/afleveringen.json` |
| Names, channel links and picture links of the presenters | `app/src/main/assets/makers.json` |

Videos, articles, pictures and comments that the app shows are not in this repository. They come straight from their
source and belong to their owners.

## Other people's work with its own licence

| What | Licence | Where |
|---|---|---|
| League Gothic | SIL Open Font License 1.1 | `app/src/main/res/font/leaguegothic.ttf`, [licence](app/src/main/assets/licenties/leaguegothic-OFL.txt) |
| Archivo Narrow | SIL Open Font License 1.1 | `app/src/main/res/font/archivonarrow.ttf`, [licence](app/src/main/assets/licenties/archivonarrow-OFL.txt) |
| SJCL | BSD 2-Clause or GPL 2.0, your choice | `app/src/main/assets/koppelen/sjcl.js`, [licence](app/src/main/assets/koppelen/LICENSE.txt) |
| AndroidX and Media3 | Apache License 2.0 | downloaded during the build, [licence](app/src/main/assets/licenties/Apache-2.0.txt) |
| ZXing core | Apache License 2.0 | downloaded during the build, same licence |

These are part of the APK too, and keep their own licence there.

---

## Nederlands

**Vrij:** alles wat de maker van deze app zelf maakte is vrijgegeven met [The Unlicense](LICENSE): de code, de teksten en
Riff. Doe ermee wat je wilt, naamsvermelding hoeft niet.

**Niet van ons, dus niet vrijgegeven:** de naam Gamekings, de logo's (ook de kiesbare iconen, de banners en de koppen), de
beelden in de screenshots, de afleveringstitels en hoofdstukken (`afleveringen.json`) en de gegevens van de presentatoren
(`makers.json`). Copyright en merken blijven van Gamekings en de andere rechthebbenden. In de tabel hierboven staat waar
alles staat. Hergebruik je de app, vervang die onderdelen dan of haal ze weg.

**Met een eigen licentie:** de lettertypen (OFL 1.1), AndroidX, Media3 en ZXing (Apache 2.0) en SJCL (BSD of GPL 2.0).
