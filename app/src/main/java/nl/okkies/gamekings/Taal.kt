package nl.okkies.gamekings

import java.util.Locale

/**
 * UI translations Dutch → English / Japanese.
 *
 * The app keeps writing its texts in Dutch; [vertaal] turns a finished Dutch UI string into the chosen language.
 * Only UI: episode titles, guests, comments, release notes and user input are never in the table, and a string
 * that is not recognised comes back unchanged. Pure Kotlin (no Android), so it runs in plain unit tests.
 *
 * Table rules:
 * - a Dutch text without braces is an exact entry;
 * - `{0}`, `{1}` … mark a dynamic part (title, number, time) that is copied as is;
 * - `{0*}` marks a dynamic part that is itself a UI text (an error message, a setting name) and is translated too.
 * Lookup order: exact → same text with its outer whitespace → ALL-CAPS variant of an entry → Dutch date →
 * patterns (most fixed text first) → split on "  ·  ", " · " or a newline and translate the parts.
 */
object Taal {
    const val NL = "nl"
    const val EN = "en"
    const val JA = "ja"
    val TALEN = listOf(NL, EN, JA)

    /** Each language named in its own language, for the setting. */
    val NAMEN = linkedMapOf(NL to "Nederlands", EN to "English", JA to "日本語")

    /** "en-GB", "ja_JP", "EN" → "en"; anything unknown → "nl". */
    fun code(taal: String?): String = taal?.lowercase()?.take(2)?.takeIf { it in TALEN } ?: NL

    /** Locale for number and date formatting in this language. */
    fun locale(taal: String?): Locale = when (code(taal)) { EN -> Locale.UK; JA -> Locale.JAPAN; else -> Locale("nl", "NL") }

    /** Language tag for speech input (RecognizerIntent.EXTRA_LANGUAGE). */
    fun spraak(taal: String?): String = when (code(taal)) { EN -> "en-GB"; JA -> "ja-JP"; else -> "nl-NL" }

    /** `lang` attribute for the key page on the phone. */
    fun html(taal: String?): String = code(taal)

    fun vertaal(taal: String?, tekst: String): String {
        val t = code(taal)
        if (t == NL || tekst.isBlank()) return tekst
        return zoek(t, tekst, 0) ?: tekst
    }

    /** True when [tekst] is in the table (exact or via a pattern/date); used by the coverage test. */
    fun bekend(tekst: String): Boolean = zoek(EN, tekst, 0) != null

    /** (nl, en, ja) of every entry in main, for tests. */
    val BASIS: List<Triple<String, String, String>> get() = REGELS.map { Triple(it.nl, it.en, it.ja) }

    /** (nl, en, ja) of every entry, main plus [erbij], for tests. */
    val TABEL: List<Triple<String, String, String>> get() = (REGELS + extra).map { Triple(it.nl, it.en, it.ja) }

    // ── lookup

    private fun kies(r: Regel, t: String) = if (t == JA) r.ja else r.en

    private fun zoek(t: String, s: String, diepte: Int): String? {
        if (diepte > 5 || s.isBlank()) return null
        VAST[s]?.let { return kies(it, t) }
        val kern = s.trim()
        if (kern != s && kern.isNotEmpty()) {
            val begin = s.indexOf(kern)
            zoek(t, kern, diepte + 1)?.let { return s.substring(0, begin) + it + s.substring(begin + kern.length) }
        }
        if (s == s.uppercase(NL_LOCALE) && s != s.lowercase(NL_LOCALE)) HOOFD[s]?.let { return kies(it, t).uppercase(locale(t)) }
        datum(t, s)?.let { return it }
        for (p in PATRONEN) {
            val m = p.regex.matchEntire(s) ?: continue
            var uit = kies(p.regel, t)
            for ((nr, plek) in p.plekken) {
                val waarde = m.groupValues[plek.first]
                val vertaald = if (plek.second) zoek(t, waarde, diepte + 1) ?: waarde else waarde
                uit = uit.replace("{$nr*}", vertaald).replace("{$nr}", vertaald)
            }
            return uit
        }
        for (sep in SCHEIDERS) {
            if (sep !in s) continue
            val delen = s.split(sep)
            val nieuw = delen.map { zoek(t, it, diepte + 1) }
            if (nieuw.any { it != null }) return delen.indices.joinToString(sep) { nieuw[it] ?: delen[it] }
        }
        return null
    }

    private val SCHEIDERS = listOf("  ·  ", " · ", "\n")
    private val NL_LOCALE = Locale("nl", "NL")

    // ── dates: Ontleden.wanneer ("za 12 dec 09:15", "za 12 dec 2024 09:15"), tiles ("12 dec. 2026"), hero ("12 dec")

    private val DATUM = Regex("""(?:(ma|di|wo|do|vr|za|zo)\.? )?(\d{1,2}) (jan|feb|mrt|apr|mei|jun|jul|aug|sep|sept|okt|nov|dec)\.?(?: (\d{4}))?(?: (\d{1,2}:\d{2}))?""")
    private val DAGEN = listOf("ma", "di", "wo", "do", "vr", "za", "zo")
    private val DAGEN_EN = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")
    private val DAGEN_JA = listOf("月", "火", "水", "木", "金", "土", "日")
    private val MAANDEN = listOf("jan", "feb", "mrt", "apr", "mei", "jun", "jul", "aug", "sep", "okt", "nov", "dec")
    private val MAANDEN_EN = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")

    private fun datum(t: String, s: String): String? {
        val m = DATUM.matchEntire(s) ?: return null
        val (dag, d, maand, jaar, tijd) = m.destructured
        val wd = DAGEN.indexOf(dag)
        val mi = MAANDEN.indexOf(if (maand == "sept") "sep" else maand)
        return if (t == JA) buildString {
            if (jaar.isNotEmpty()) append(jaar).append('年')
            append(mi + 1).append('月').append(d).append('日')
            if (wd >= 0) append('(').append(DAGEN_JA[wd]).append(')')
            if (tijd.isNotEmpty()) append(' ').append(tijd)
        } else listOfNotNull(if (wd >= 0) DAGEN_EN[wd] else null, d, MAANDEN_EN[mi], jaar.ifEmpty { null }, tijd.ifEmpty { null })
            .joinToString(" ")
    }

    // ── table

    private class Regel(val nl: String, val en: String, val ja: String)
    private class Patroon(val regel: Regel, val regex: Regex, val plekken: Map<Int, Pair<Int, Boolean>>, val vast: Int)

    private val PLEK = Regex("""\{(\d)(\*?)\}""")

    private fun patroon(r: Regel): Patroon {
        val sb = StringBuilder()
        val plekken = LinkedHashMap<Int, Pair<Int, Boolean>>()
        var vorige = 0
        var groep = 0
        for (m in PLEK.findAll(r.nl)) {
            sb.append(Regex.escape(r.nl.substring(vorige, m.range.first)))
            sb.append("(.*?)")
            plekken[m.groupValues[1].toInt()] = (++groep) to (m.groupValues[2] == "*")
            vorige = m.range.last + 1
        }
        sb.append(Regex.escape(r.nl.substring(vorige)))
        return Patroon(r, Regex(sb.toString(), RegexOption.DOT_MATCHES_ALL), plekken, r.nl.replace(PLEK, "").length)
    }

    private fun r(nl: String, en: String, ja: String) = Regel(nl, en, ja)

    /** Same text in every language: brand names, proper names, jokes that stay as they are. */
    private fun gelijk(s: String) = Regel(s, s, s)

    private val REGELS: List<Regel> = listOf(
        // ── names and brands (deliberately the same in every language)
        gelijk("Gamekings"), gelijk("Vault"), gelijk("Premium"), gelijk("● LIVE"), gelijk("YouTube"), gelijk("Twitch"),
        gelijk("Gemini"), gelijk("Disqus"), gelijk("Gamekings Premium"), gelijk("Gamekings Shop"), gelijk("Brievenmaandag"),
        gelijk("Cloudflare Workers AI Free"), gelijk("gamekings.tv/get-premium"), gelijk("G (2016)"), gelijk("Game KINGS (2011–2017)"),
        gelijk("Like"), gelijk("✓ Liked"), gelijk("Sign in to YouTube"),
        gelijk("Scan the QR code or open the link on your phone, then enter this code."),
        gelijk("Waiting for sign-in…"), gelijk("Code expired. Press Try again."),
        gelijk("Could not start sign-in. Press Try again."), gelijk("Try again"), gelijk("Close"),
        gelijk("YouTube connected"), gelijk("Index not configured"), gelijk("Could not update like"),
        gelijk("Niet beschikbaar in deze build."), gelijk("Geen video open."), gelijk("Geen YouTube-login open."),
        gelijk("Riff"), gelijk("Often imitated, never duplicated."), gelijk("✓ {0*}"), gelijk("Uber nerd"), gelijk("Cloudflare"), gelijk("Cloudflare Free"),
        gelijk("Nerd Culture"), gelijk("gamekings.tv"), gelijk("gamekings.tv/\nget-premium"), gelijk("gamekingsmerch.\nmyshopify.com"),
        gelijk("Nederlands"), gelijk("English"), gelijk("Kengo · 日本語"), gelijk("Nederlands, English, Kengo"),

        // ── general
        r("Laden…", "Loading…", "読み込み中…"),
        r("Fout", "Error", "エラー"),
        r("Mislukt", "Failed", "失敗しました"),
        r("Terug", "Back", "戻る"),
        r("Annuleren", "Cancel", "キャンセル"),
        r("Openen", "Open", "開く"),
        r("Kies", "Choose", "選択"),
        r("Toon", "Show", "表示"),
        r("Wissel", "Switch", "切替"),
        r("Wijzig", "Change", "変更"),
        r("Wijzigen", "Change", "変更"),
        r("Bewaren", "Save", "保存"),
        r("Aan", "On", "オン"),
        r("Uit", "Off", "オフ"),
        r("aan", "on", "オン"),
        r("uit", "off", "オフ"),
        r("Volgende", "Next", "次へ"),
        r("Volgende ({0})", "Next ({0})", "次へ ({0})"),
        r("Ongedaan maken", "Undo", "元に戻す"),
        r("Kijken", "Watch", "見る"),
        r("Nieuw", "New", "新着"),
        r("nieuw", "new", "新着"),
        r("Zoeken", "Search", "検索"),
        r("Steun", "Support", "応援"),
        r("Nieuws", "News", "ニュース"),
        r("Instellingen", "Settings", "設定"),
        r("Account", "Account", "アカウント"),
        r("Gamekings is niet bereikbaar. Controleer de internetverbinding.",
            "Can't reach Gamekings. Check the internet connection.", "Gamekingsに接続できません。インターネット接続を確認してください。"),
        r("Gamekings antwoordt niet (HTTP {0})", "Gamekings isn't responding (HTTP {0})", "Gamekingsが応答しません (HTTP {0})"),
        r("HTTP {0}", "HTTP {0}", "HTTP {0}"),
        r("te veel redirects", "too many redirects", "リダイレクトが多すぎます"),
        r("redirect zonder Location", "redirect without Location", "Locationのないリダイレクト"),

        // ── dates and times (Ontleden)
        r("vandaag {0}", "today {0}", "今日 {0}"),
        r("gisteren {0}", "yesterday {0}", "昨日 {0}"),
        r("nog {0} min", "{0} min left", "残り{0}分"),
        r("verder bij {0} ({1})", "continue at {0} ({1})", "{1}で{0}まで視聴"),
        r("Verder bij {0} ({1})", "Continue at {0} ({1})", "{1}で{0}まで視聴"),

        // ── home screen (HoofdActivity, Tegels)
        r("Later kijken", "Watch later", "後で見る"),
        r("Uit Later kijken", "Remove from Watch later", "後で見るから削除"),
        r("Bekeken", "Watched", "視聴済み"),
        r("Markeer als bekeken", "Mark as watched", "視聴済みにする"),
        r("Markeer als niet bekeken", "Mark as unwatched", "未視聴にする"),
        r("Alles hiervóór als bekeken", "Mark earlier episodes as watched", "これより前をすべて視聴済みにする"),
        r("Alle oudere afleveringen van dit programma markeren?", "Mark all earlier episodes of this show as watched?", "この番組のこれより前の回をすべて視聴済みにしますか？"),
        r("Bijgewerkt", "Updated", "更新しました"),
        r("Bijwerken mislukt", "Update failed", "更新に失敗しました"),
        r("Verder kijken vanaf {0}", "Resume at {0}", "{0} から再開"),
        r("Opnieuw vanaf begin", "Start over", "最初から再生"),
        r("Vorige aflevering", "Previous episode", "前のエピソード"),
        r("Steun de makers", "Support the creators", "クリエイターを応援"),
        r("Verder kijken", "Continue watching", "続きを見る"),
        r("alles, nieuwste eerst", "everything, newest first", "すべて、新しい順"),
        r("de nieuwste video's van YouTube", "the newest videos from YouTube", "YouTubeの最新動画"),
        r("het YouTube-archief", "the YouTube archive", "YouTubeアーカイブ"),
        r("het YouTube-archief, nieuwste eerst", "the YouTube archive, newest first", "YouTubeアーカイブ、新しい順"),
        r("geheime rij", "secret row", "秘密の列"),
        r("Gamekings is nu live  ·  YouTube en Twitch", "Gamekings is live now  ·  YouTube and Twitch", "Gamekingsが配信中  ·  YouTubeとTwitch"),
        r("Je was op {0}. ▶ speelt verder.", "You were at {0}. ▶ resumes.", "{0}まで視聴済み。▶で続きを再生。"),
        r("{0*}. ▶ speelt verder.", "{0*}. ▶ resumes.", "{0*}。▶で続きを再生。"),
        r("Alles van", "All of", "すべて見る"),
        r("Alles van\n{0}  →", "All of\n{0}  →", "すべて見る\n{0}  →"),
        r("Gamekings is nu live", "Gamekings is live now", "Gamekingsが配信中"),
        r("Live", "Live", "ライブ"),
        r("YouTube-video", "YouTube video", "YouTube動画"),
        r("Nieuw op YouTube", "New on YouTube", "YouTubeの新着"),
        r("Afleveringen", "Episodes", "エピソード"),
        r("Het YouTube-kanaal is niet bereikbaar.", "The YouTube channel can't be reached.", "YouTubeチャンネルに接続できません。"),
        r("Gamekings is niet bereikbaar.", "Can't reach Gamekings.", "Gamekingsに接続できません。"),

        // ── Vault (Extra)
        r("De Vault heeft de index-dienst nodig (zie README).", "The Vault needs the index service (see README).",
            "Vaultにはインデックスサービスが必要です（READMEを参照）。"),
        r("Nieuw in de Vault", "New in the Vault", "Vaultの新着"),
        r("{0} video's", "{0} videos", "動画{0}本"),

        // ── after an episode / comments (Extra)
        r("Aflevering afgelopen", "Episode finished", "エピソード終了"),
        r("Reacties", "Comments", "コメント"),
        r("Reacties  ·  {0}", "Comments  ·  {0}", "コメント  ·  {0}"),
        r("Vond je hem goed?", "Did you like it?", "気に入りましたか？"),
        r("Ja, goed!", "Yes, liked it!", "はい、良かった！"),
        r("Aanbevolen op gamekings.tv", "Recommended on gamekings.tv", "gamekings.tvでおすすめしました"),
        r("Eén tik, nooit vanzelf. Telt als ‘aanbevolen’ in de Disqus onder de aflevering.",
            "One tap, never automatic. Counts as ‘recommended’ in the Disqus under the episode.",
            "ワンタップのみで、自動では送信しません。エピソード下のDisqusで「おすすめ」として数えられます。"),
        r("Reageer op je telefoon", "Comment on your phone", "スマホでコメント"),
        r("Reageren op je telefoon", "Comment on your phone", "スマホでコメント"),
        r("Schrijf en stem met je eigen Disqus-account op gamekings.tv.", "Write and vote with your own Disqus account on gamekings.tv.",
            "gamekings.tvで自分のDisqusアカウントを使ってコメントや投票ができます。"),
        r("Bij deze video staan de reacties op YouTube.", "The comments for this video are on YouTube.", "この動画のコメントはYouTubeにあります。"),
        r("Gast", "Guest", "ゲスト"),
        r("Terug naar de video", "Back to the video", "動画に戻る"),
        r("Deze video staat alleen op YouTube. Bekijk de reacties op je telefoon.", "This video is only on YouTube. See the comments on your phone.",
            "この動画はYouTubeのみにあります。コメントはスマホで見てください。"),
        r("Reacties laden lukt niet.", "Comments won't load.", "コメントを読み込めません。"),
        r("Wie zit erin?", "Who's in it?", "出演者"),
        r("YouTube-video's afspelen met", "Play YouTube videos with", "YouTube動画の再生アプリ"),
        r("YouTube-app", "YouTube app", "YouTubeアプリ"),
        r("Nog niet gekozen", "Not chosen yet", "未選択"),
        r("Niet meer op deze tv", "No longer on this TV", "このテレビにはもうありません"),
        r("In de YouTube-app zie je reclame, tenzij je YouTube Premium hebt.",
            "The YouTube app shows ads unless you have YouTube Premium.",
            "YouTube Premiumに加入していない場合、YouTubeアプリでは広告が表示されます。"),
        r("Geen", "None", "なし"),
        r("Geen YouTube Premium? Kies een andere YouTube-app die je zelf hebt geïnstalleerd, of In de app.",
            "No YouTube Premium? Pick another YouTube app you installed yourself, or In the app.",
            "YouTube Premiumをお持ちでない場合は、自分でインストールした別のYouTubeアプリか「アプリ内」を選んでください。"),
        r("De app die je koos staat niet meer op deze tv.", "The app you chose is no longer on this TV.", "選んだアプリはこのテレビにもうありません。"),
        r("Geldt voor alle YouTube-video's in de app. Later wijzigen kan bij Instellingen → Afspelen.",
            "Applies to all YouTube videos in the app. You can change it later in Settings → Playback.",
            "アプリ内のすべてのYouTube動画に適用されます。後から 設定 → 再生 で変更できます。"),
        r("{0} startte niet. De video opent nu in de YouTube-app.", "{0} didn't start. The video opens in the YouTube app instead.",
            "{0}を起動できませんでした。動画はYouTubeアプリで開きます。"),
        r("Updates", "Updates", "アップデート"),
        r("Huidige versie", "Current version", "現在のバージョン"),
        r("Je hebt de nieuwste", "You have the latest", "最新版です"),
        r("{0} staat klaar", "{0} is ready", "{0}の準備ができました"),
        r("Nu updaten", "Update now", "今すぐアップデート"),
        r("Zoeken naar updates", "Check for updates", "アップデートを確認"),
        r("Automatisch bijwerken", "Update automatically", "自動アップデート"),
        r("Zoekt één keer per dag, als je de app opent", "Checks once a day, when you open the app", "1日1回、アプリを開いたときに確認します"),
        r("Deze versie zoekt niet zelf naar updates", "This version doesn't check for updates itself", "このバージョンは自動でアップデートを確認しません"),
        r("Zoeken naar updates lukte niet", "Couldn't check for updates", "アップデートを確認できませんでした"),
        r("Nog niet gezocht naar updates", "Not checked for updates yet", "まだアップデートを確認していません"),
        r("Laatst gezocht {0}", "Last checked {0}", "最終確認 {0}"),
        r("Je hebt nu {0}  ·  {1}", "You have {0}  ·  {1}", "現在のバージョン {0}  ·  {1}"),
        r("Automatisch bijwerken zet je aan of uit bij Instellingen → Over deze app → Updates.",
            "Turn automatic updates on or off in Settings → About this app → Updates.",
            "自動アップデートは 設定 → このアプリについて → アップデート でオン・オフできます。"),
        r("Update niet geïnstalleerd. Probeer opnieuw bij Instellingen → Over deze app → Updates.",
            "Update not installed. Try again in Settings → About this app → Updates.",
            "アップデートはインストールされませんでした。設定 → このアプリについて → アップデート からもう一度お試しください。"),
        r("YouTube of Twitch","YouTube or Twitch","YouTube または Twitch"),
        r("Sponsor", "Sponsor", "スポンサー"),
        r("Stem op je telefoon via de reactiepagina.", "Vote on your phone via the comments page.", "コメントページからスマホで投票してください。"),
        r("Scan: je komt bij de reacties.", "Scan: it takes you to the comments.", "スキャンするとコメント欄が開きます。"),
        r("Van gamekings.tv. Alleen lezen; omhoog/omlaag om te scrollen.", "From gamekings.tv. Read only; up/down to scroll.",
            "gamekings.tvより。閲覧のみ。上下キーでスクロール。"),
        r("Nog geen reacties.", "No comments yet.", "まだコメントはありません。"),
        r("Nog geen reacties. Wees de eerste, via de QR.", "No comments yet. Be the first, via the QR code.",
            "まだコメントはありません。QRコードから最初のコメントをどうぞ。"),
        r("Reacties niet te laden: {0*}", "Couldn't load comments: {0*}", "コメントを読み込めません: {0*}"),
        r("Reacties lezen gaat via de index-dienst.", "Reading comments goes through the index service.",
            "コメントの閲覧にはインデックスサービスが必要です。"),

        // ── news reader (Extra)
        r("Even de koppen ophalen…", "Fetching the headlines…", "見出しを取得中…"),
        r("Geen nieuws te halen.", "Couldn't fetch any news.", "ニュースを取得できません。"),
        r("Geen nieuws te halen. {0*}", "Couldn't fetch any news. {0*}", "ニュースを取得できません。{0*}"),
        r("Geen nieuws vandaag.", "No news today.", "今日のニュースはありません。"),
        r("Nieuwslezer", "News reader", "ニュースリーダー"),
        r("De nieuwskoppen in tekstballonnen", "The headlines in speech bubbles", "見出しを吹き出しで表示"),

        // ── disclaimers (Extra, Schermen, Instellingen)
        r("Let op: deze app is voor 100% met AI gemaakt, geprompt terwijl er een kat werd vermaakt met een kattenspeeltje.\n\n" +
            "Modern day luddites worden niet vergoed voor medische complicaties die zij oplopen bij het gebruik van deze app.",
            "Note: this app was made 100% with AI, prompted while a cat was being entertained with a cat toy.\n\n" +
                "Modern day luddites will not be compensated for medical complications they suffer from using this app.",
            "ご注意: このアプリは100% AIで作られました。猫をおもちゃであやしながらプロンプトを書いています。\n\n" +
                "現代のラッダイトが本アプリの使用で被った医学的合併症について、補償は一切ありません。"),
        r("Prima", "Got it", "了解"),
        r("Onofficiële fan-app, gemaakt door een kijker. Er gaat geen geld, commissie of affiliate naar de maker: " +
            "elke aankoop en elk Premium-abonnement gaat rechtstreeks naar Gamekings.",
            "Unofficial fan app, made by a viewer. No money, commission or affiliate goes to the maker: " +
                "every purchase and every Premium subscription goes straight to Gamekings.",
            "視聴者が作った非公式ファンアプリです。制作者にお金・手数料・アフィリエイト収入は一切入りません。" +
                "購入とPremiumの購読はすべてGamekingsに直接届きます。"),
        r("Onofficiële fan-app", "Unofficial fan app", "非公式ファンアプリ"),
        r("Gemaakt door een kijker, niet door of namens Gamekings. Naam en logo zijn van Gamekings.\n{0*}\n\n" +
            "Broncode en licentie: zie de README van het project.",
            "Made by a viewer, not by or on behalf of Gamekings. Name and logo belong to Gamekings.\n{0*}\n\n" +
                "Source code and licence: see the project's README.",
            "視聴者が作ったアプリで、Gamekingsによるもの、またはGamekingsを代表するものではありません。名称とロゴはGamekingsに帰属します。\n{0*}\n\n" +
                "ソースコードとライセンス: プロジェクトのREADMEを参照してください。"),
        r("Disclaimer", "Disclaimer", "免責事項"),
        r("Het scherm van de eerste keer nog eens", "The first-run screen once more", "初回起動時の画面をもう一度"),

        // ── app icon (Extra, Eigen)
        r("App-icoon", "App icon", "アプリアイコン"),
        r("Huidig logo (2017–nu)", "Current logo (2017–now)", "現在のロゴ (2017–現在)"),
        r("Huidig logo", "Current logo", "現在のロゴ"),
        r("Blokletters (2017)", "Block letters (2017)", "ブロック体 (2017)"),
        r("Geel (2017)", "Yellow (2017)", "黄色 (2017)"),
        r("Huidig of een oud Gamekings-logo", "Current or an old Gamekings logo", "現在のロゴまたは昔のGamekingsロゴ"),
        r("Het huidige logo of een oud logo dat Gamekings zelf gebruikte. Op het thuisscherm wisselt het icoon zodra je de app verlaat.",
            "The current logo or an old logo Gamekings used themselves. On the home screen the icon changes as soon as you leave the app.",
            "現在のロゴ、またはGamekingsがかつて使っていたロゴです。ホーム画面のアイコンはアプリを閉じると切り替わります。"),
        r("In gebruik", "In use", "使用中"),
        r("onbekend icoon {0}", "unknown icon {0}", "不明なアイコン: {0}"),

        // ── secret row (Geheim)
        r("Je vond de geheime rij: Brievenmaandag staat nu onderaan het startscherm.",
            "You found the secret row: Brievenmaandag is now at the bottom of the home screen.",
            "秘密の列を見つけました。Brievenmaandagがホーム画面の一番下に追加されました。"),

        // ── articles (Artikel)
        r("Artikel", "Article", "記事"),
        r("Koppelingen", "Links", "リンク"),
        r("Links", "Links", "リンク"),
        r("Geen koppelingen in dit artikel.", "No links in this article.", "この記事にリンクはありません。"),
        r("Open op je telefoon", "Open on your phone", "スマホで開く"),
        r("Lees op je telefoon", "Read on your phone", "スマホで読む"),
        r("▲▼ lezen  ·  P+/P− tekstgrootte  ·  terug", "▲▼ read  ·  P+/P− text size  ·  back", "▲▼ 読む  ·  P+/P− 文字サイズ  ·  戻る"),
        r("Dit artikel laat zich niet laden: {0*}. De QR hieronder opent het op je telefoon.",
            "This article won't load: {0*}. The QR code below opens it on your phone.",
            "この記事を読み込めません: {0*}。下のQRコードからスマホで開けます。"),
        r("▶ Video uit de tekst", "▶ Video from the text", "▶ 本文の動画"),
        r("▶ Bekijk de video", "▶ Watch the video", "▶ 動画を見る"),
        r("Het artikel is nog niet geladen.", "The article hasn't loaded yet.", "記事はまだ読み込まれていません。"),
        r("Scan om het artikel op je telefoon te lezen.", "Scan to read the article on your phone.", "スキャンしてスマホで記事を読めます。"),
        r("Dit artikel staat niet (meer) op Gamekings.", "This article is not (or no longer) on Gamekings.",
            "この記事はGamekingsにありません（削除された可能性があります）。"),

        // ── list / search (LijstActivity)
        r("Alle video's", "All videos", "すべての動画"),
        r("Typ wat je zoekt en druk op OK.", "Type what you're looking for and press OK.", "検索語を入力してOKを押してください。"),
        r("Zoek een aflevering", "Search for an episode", "エピソードを検索"),
        r("Zoekresultaten voor \"{0}\"", "Search results for \"{0}\"", "「{0}」の検索結果"),
        r("Zoekresultaten voor \"{0}\" (site en Vault)", "Search results for \"{0}\" (site and Vault)", "「{0}」の検索結果（サイトとVault）"),
        r("Vault-reeks, nieuwste eerst", "Vault series, newest first", "Vaultシリーズ、新しい順"),
        r("{0}, nieuwste eerst", "{0}, newest first", "{0}、新しい順"),
        r("(site en Vault)", "(site and Vault)", "（サイトとVault）"),
        r("Inloggen met je telefoon", "Log in with your phone", "スマホでログイン"),
        r("nog geen login (Account)", "no login yet (Account)", "未ログイン（アカウント）"),
        r("Niets gevonden voor \"{0}\".", "Nothing found for \"{0}\".", "「{0}」は見つかりませんでした。"),
        r("Geen afleveringen gevonden.", "No episodes found.", "エピソードが見つかりません。"),
        r("Geen aflevering gevonden.", "No episode found.", "エピソードが見つかりません。"),

        // ── login (LijstActivity InlogActivity, Site)
        r("Gamekings-account", "Gamekings account", "Gamekingsアカウント"),
        r("Log in met je Gamekings-account; daarna start de aflevering vanzelf.",
            "Log in with your Gamekings account; the episode then starts by itself.",
            "Gamekingsアカウントでログインすると、エピソードが自動で始まります。"),
        r("Ingesteld voor {0}. Vul opnieuw in om te wijzigen.", "Set up for {0}. Fill in again to change.",
            "{0}で設定済みです。変更するには再入力してください。"),
        r("Nog geen login ingesteld.", "No login set up yet.", "ログインはまだ設定されていません。"),
        r("E-mail of gebruikersnaam", "Email or username", "メールアドレスまたはユーザー名"),
        r("Wachtwoord", "Password", "パスワード"),
        r("Opslaan en testen", "Save and test", "保存してテスト"),
        r("Gelukt. Je kunt terug.", "Done. You can go back.", "完了しました。戻れます。"),
        r("Nog geen Gamekings-login ingesteld.", "No Gamekings login set up yet.", "Gamekingsのログインがまだ設定されていません。"),
        r("Inloggen bij Gamekings mislukt. Klopt de gebruikersnaam en het wachtwoord?",
            "Logging in to Gamekings failed. Are the username and password correct?",
            "Gamekingsへのログインに失敗しました。ユーザー名とパスワードは正しいですか？"),
        r("Ingelogd, maar geen toegang tot deze aflevering. Controleer je Premium-toegang.",
            "Logged in, but no access to this episode. Check your Premium access.",
            "ログイン済みですが、このエピソードにアクセスできません。Premiumの権限を確認してください。"),
        r("Account is intussen gewijzigd.", "The account was changed in the meantime.", "その間にアカウントが変更されました。"),

        // ── player (SpelerActivity, Site, Spelers)
        r("{0}\n\nLaden…", "{0}\n\nLoading…", "{0}\n\n読み込み中…"),
        r("{0}\n\n{1*}\n\nDruk op terug.", "{0}\n\n{1*}\n\nPress back.", "{0}\n\n{1*}\n\n戻るを押してください。"),
        r("Afspelen lukt niet ({0}).\n\nDruk op terug en probeer opnieuw.", "Playback failed ({0}).\n\nPress back and try again.",
            "再生できません ({0})。\n\n戻るを押して、もう一度お試しください。"),
        r("Druk op terug.", "Press back.", "戻るを押してください。"),
        r("Geen YouTube-stream gevonden.", "No YouTube stream found.", "YouTubeのストリームが見つかりません。"),
        r("← →  YouTube   ·   OK  kiezen   ·   Terug  sluiten   ·   ↓  reacties na sluiten",
            "← →  YouTube   ·   OK  choose   ·   Back  close   ·   ↓  comments after closing",
            "← →  YouTube   ·   OK  選択   ·   戻る  閉じる   ·   ↓  閉じた後にコメント"),
        r("Verder vanaf {0}", "Resuming from {0}", "{0}から再開"),
        r("Geen video gevonden op deze pagina.", "No video found on this page.", "このページに動画が見つかりません。"),
        r("De videospeler van Gamekings is veranderd; deze app moet bijgewerkt worden.",
            "Gamekings' video player has changed; this app needs an update.",
            "Gamekingsの動画プレーヤーが変更されました。このアプリの更新が必要です。"),
        r("YouTube (standaard)", "YouTube (default)", "YouTube（標準）"),
        r("In de app (YouTube-speler)", "In the app (YouTube player)", "アプリ内（YouTubeプレーヤー）"),
        r("In de app (officiële YouTube-speler)", "In the app (official YouTube player)", "アプリ内（公式YouTubeプレーヤー）"),
        r("Geen app op deze tv die dit kan openen.", "No app on this TV can open this.", "このテレビにはこれを開けるアプリがありません。"),
        r("Waarmee speel je YouTube-video's?", "What do you play YouTube videos with?", "YouTube動画を何で再生しますか？"),
        r("Vault-video's openen in een andere app. Kies er één; later wijzigen kan bij Instellingen → Afspelen.",
            "Vault videos open in another app. Pick one; you can change it later in Settings → Playback.",
            "Vaultの動画は別のアプリで開きます。1つ選んでください。後から 設定 → 再生 で変更できます。"),
        r("{0}  ·  aanbevolen, met je Premium", "{0}  ·  recommended, with your Premium", "{0}  ·  おすすめ、Premium対応"),
        r("De video kon niet laden", "The video couldn't load", "動画を読み込めませんでした"),
        r("Open in YouTube", "Open in YouTube", "YouTubeで開く"),

        // ── Premium / support (Schermen)
        r("Deze aflevering is alleen voor Premium-leden.", "This episode is for Premium members only.", "このエピソードはPremium会員限定です。"),
        r("Nog geen Premium?", "No Premium yet?", "まだPremiumではありませんか？"),
        r("Scan met je telefoon en sluit het af op gamekings.tv.", "Scan with your phone and subscribe on gamekings.tv.",
            "スマホでスキャンして、gamekings.tvで登録してください。"),
        r("Daarna hier inloggen; de aflevering start dan vanzelf.", "Then log in here; the episode starts by itself.",
            "その後ここでログインすると、エピソードが自動で始まります。"),
        r("Heb je al een account?", "Already have an account?", "アカウントをお持ちですか？"),
        r("Inloggen", "Log in", "ログイン"),
        r("Steun Gamekings", "Support Gamekings", "Gamekingsを応援"),
        r("Kopen gaat op je telefoon: scan de code. In de app wordt niets betaald.",
            "Buying happens on your phone: scan the code. Nothing is paid in the app.",
            "購入はスマホで行います。コードをスキャンしてください。アプリ内での支払いはありません。"),
        r("Alle premium-afleveringen en meer.", "All premium episodes and more.", "すべてのプレミアムエピソードなど。"),
        r("Shirts, caps en meer.\nPrijs en voorraad uit de shop zelf.", "Shirts, caps and more.\nPrice and stock from the shop itself.",
            "シャツ、キャップなど。\n価格と在庫はショップから取得しています。"),
        r("Uitgelicht in de shop", "Featured in the shop", "ショップのおすすめ"),
        r("in de shop\nbekijken", "view in\nthe shop", "ショップで\n見る"),
        r("Maak een gekke foto", "Make a silly photo", "おもしろ写真を作る"),
        r("Foto nog niet geladen", "Photo not loaded yet", "写真はまだ読み込まれていません"),
        r("QR-code naar {0}", "QR code to {0}", "{0}へのQRコード"),
        r("Je merchfoto wordt gemaakt…", "Making your merch photo…", "グッズ写真を作成中…"),
        r("Foto maken mislukt. Controleer je sleutel en gratis daglimiet.", "Couldn't make the photo. Check your key and free daily limit.",
            "写真を作成できませんでした。キーと無料の1日上限を確認してください。"),

        // ── settings rows (Catalogus.Instelling, Instellingen)
        r("Afspelen", "Playback", "再生"),
        r("Vraag het Gamekings", "Ask Gamekings", "Gamekingsに聞く"),
        r("Startscherm", "Home screen", "ホーム画面"),
        r("Kijkstand en sync", "Watch progress and sync", "視聴状況と同期"),
        r("Over deze app", "About this app", "このアプリについて"),
        r("Hulp", "Help", "ヘルプ"),
        r("Podcast", "Podcast", "ポッドキャスト"),
        gelijk("Einde van de Week Live"), gelijk("Gamekings Daily"),
        r("Deze rij laadt nu niet. Ga terug en probeer het opnieuw.", "This row isn't loading right now. Go back and try again.",
            "この列は現在読み込めません。戻ってもう一度お試しください。"),
        r("Hoofdmenu: Podcast, Vault, Zoeken, Nieuws", "Main menu: Podcast, Vault, Search, News", "メインメニュー：ポッドキャスト、Vault、検索、ニュース"),
        r("Aflevering openen", "Open the episode", "エピソードを開く"),
        r("OK vasthouden", "Hold OK", "OKを長押し"),
        r("Meteen afspelen", "Play right away", "すぐに再生"),
        r("Tijdens een video", "During a video", "動画の再生中"),
        r("Pauze en verder", "Pause and resume", "一時停止と再開"),
        r("Terug en vooruit spoelen", "Skip back and forward", "早戻しと早送り"),
        r("Bedieningsbalk, of de knoppen van YouTube", "Control bar, or YouTube's own buttons", "操作バー、またはYouTubeのボタン"),
        r("↓ of ondertitelknop", "↓ or the subtitle button", "↓ または字幕ボタン"),
        r("Reacties lezen", "Read the comments", "コメントを読む"),
        r("Stoppen. De app onthoudt waar je was", "Stop. The app remembers where you were", "停止（続きの位置を記憶します）"),
        r("In een andere app, zoals YouTube, gelden de knoppen van die app.", "In another app, such as YouTube, that app's own buttons apply.",
            "YouTubeなど別のアプリでは、そのアプリの操作になります。"),
        r("In een artikel", "In an article", "記事の画面"),
        r("Lezen", "Read", "読む"),
        r("P+ en P−", "CH+ and CH−", "CH+ と CH−"),
        r("Tekst groter en kleiner", "Larger and smaller text", "文字を大きく・小さく"),
        r("← → en OK", "← → and OK", "← → と OK"),
        r("Knoppen onderaan", "Buttons at the bottom", "下のボタン"),
        r("QR-code", "QR code", "QRコード"),
        r("Instellingen → Account → Telefoon, of de knop Telefoon bij Zoeken", "Settings → Account → Phone, or the Phone button in Search",
            "設定 → アカウント → スマホ、または検索画面の「スマホ」ボタン"),
        r("Taal", "Language", "言語"),
        r("In de app", "In the app", "アプリ内"),
        r("Rijen", "Rows", "列"),
        r("Zichtbaarheid en volgorde", "Visibility and order", "表示と並び順"),
        r("Kies wat je ziet en in welke volgorde", "Choose what you see and in which order", "表示する列と順番を選択"),
        r("Terug naar standaard", "Back to default", "標準に戻す"),
        r("Herstel", "Reset", "リセット"),
        r("Ongeldige rij", "Invalid row", "無効な列"),
        r("Tonen", "Show", "表示"),
        r("Positie {0}", "Position {0}", "{0}番目"),
        r("Omhoog", "Up", "上へ"),
        r("Omlaag", "Down", "下へ"),
        r("Riff-geluid", "Riff sound", "Riffの音"),
        r("Tikgeluid bij tekst", "Tick sound with text", "テキスト表示時のタイプ音"),
        r("Telefoon", "Phone", "スマホ"),
        r("Koppelen en bedienen", "Pair and control", "連携して操作"),
        r("Gekke merchfoto", "Silly merch photo", "おもしろグッズ写真"),
        r("Assistent koppelen", "Pair assistant", "アシスタントと連携"),
        r("Maak een gekke merchfoto met je eigen gratis Cloudflare-account. Alleen als je zelf een foto vraagt, sturen we het plaatje naar Cloudflare.",
            "Make a silly merch photo with your own free Cloudflare account. The picture only goes to Cloudflare when you ask for a photo yourself.",
            "自分の無料Cloudflareアカウントでおもしろグッズ写真を作れます。画像がCloudflareに送られるのは、自分で写真をリクエストしたときだけです。"),
        r("Vragen toestaan", "Allow questions", "質問を許可"),
        r("Merchfoto’s toestaan", "Allow merch photos", "グッズ写真を許可"),
        r("Vault afspelen met", "Play Vault with", "Vaultの再生アプリ"),
        r("YouTube-app, een andere app of in de app", "YouTube app, another app or in the app", "YouTubeアプリ、他のアプリ、またはアプリ内"),
        r("Volgende aflevering", "Next episode", "次のエピソード"),
        r("Start na 10 s aftellen; terug = stoppen", "Starts after a 10 s countdown; back = stop", "10秒のカウントダウン後に開始。戻る = 停止"),
        r("Spoelstap links/rechts", "Skip step left/right", "左右のスキップ幅"),
        r("In seconden", "In seconds", "秒単位"),
        r("{0} seconden", "{0} seconds", "{0}秒"),
        r("Naar {0} s", "To {0} s", "{0}秒にする"),
        r("Vault-rij op het startscherm", "Vault row on the home screen", "ホーム画面のVault列"),
        r("Nieuwste Vault-video's onder Premium", "Latest Vault videos below Premium", "Premiumの下に最新のVault動画"),
        r("LIVE-banner", "LIVE banner", "LIVEバナー"),
        r("Bovenaan als Gamekings live is", "At the top when Gamekings is live", "Gamekingsの配信中は上部に表示"),
        r("Tekstgrootte nieuws", "News text size", "ニュースの文字サイズ"),
        r("Artikelen op de tv; ook met P+/P− tijdens het lezen", "Articles on the TV; also with P+/P− while reading",
            "テレビで読む記事。読書中はP+/P−でも変更可"),
        r("{0} % · ook met P+/P− tijdens het lezen", "{0} % · also with P+/P− while reading", "{0} % · 読書中はP+/P−でも変更可"),
        r("Live kijken via", "Watch live via", "ライブの視聴方法"),
        r("YouTube (met je Premium) of Twitch", "YouTube (with your Premium) or Twitch", "YouTube（Premium対応）またはTwitch"),
        r("Kijkstand op alle tv's", "Watch progress on all TVs", "全テレビで視聴状況を共有"),
        r("De laatste wijziging telt, ook bij Niet bekeken", "The last change wins, including Mark unwatched", "未視聴への変更も含め、最新の変更を優先します"),
        r("Automatisch op updates letten", "Check for updates automatically", "アップデートを自動確認"),
        r("Hooguit één keer per dag, bij openen", "At most once a day, on opening", "起動時に1日1回まで"),
        r("Update installeren", "Install update", "アップデートをインストール"),
        r("Installeren", "Install", "インストール"),
        r("Automatische updates", "Automatic updates", "自動アップデート"),
        r("Uit · {0}", "Off · {0}", "オフ · {0}"),
        r("Sleutel", "Key", "キー"),
        r("Sleutel wissen en uitschakelen", "Delete key and turn off", "キーを削除して無効化"),
        r("Scan de QR-code met je telefoon", "Scan the QR code with your phone", "スマホでQRコードをスキャン"),
        r("Alleen op jouw verzoek", "Only when you ask", "リクエスト時のみ"),
        r("Typ of spreek je vraag in", "Type or speak your question", "質問を入力または音声で入力"),
        r("Vraag", "Ask", "質問"),
        r("Merch · Cloudflare Free", "Merch · Cloudflare Free", "グッズ · Cloudflare Free"),
        r("Ingelogd als {0}", "Logged in as {0}", "{0}としてログイン中"),
        r("Nog niet ingelogd", "Not logged in yet", "未ログイン"),
        r("Uitloggen", "Log out", "ログアウト"),
        r("Wist de login op deze tv", "Removes the login from this TV", "このテレビのログイン情報を消去"),
        r("QR naar gamekings.tv/get-premium", "QR to gamekings.tv/get-premium", "gamekings.tv/get-premiumへのQR"),
        r("Toon QR", "Show QR", "QRを表示"),
        r("Aanbevelen en reacties omhoog stemmen vanaf de tv", "Recommend and upvote comments from the TV",
            "テレビからおすすめやコメントへの高評価"),
        r("Koppelen", "Link", "連携"),
        r("Premium en merch via QR", "Premium and merch via QR", "PremiumとグッズはQRから"),
        r("Nu synchroniseren", "Sync now", "今すぐ同期"),
        r("Nu syncen", "Sync now", "今すぐ同期"),
        r("Deze tv heet \"{0}\"", "This TV is called \"{0}\"", "このテレビの名前は「{0}」"),
        r("Niet ingesteld (zie README)", "Not set up (see README)", "未設定（READMEを参照）"),
        r("Diagnose", "Diagnostics", "診断"),
        r("Logboek, versie, tv en netwerk; geheimen gemaskeerd", "Log, version, TV and network; secrets masked",
            "ログ、バージョン、テレビ、ネットワーク。機密情報は伏せ字"),
        r("Delen via QR", "Share via QR", "QRで共有"),
        r("Diagnose bewaren", "Save diagnostics", "診断を保存"),
        r("Als bestand op de tv", "As a file on the TV", "テレビにファイルとして保存"),
        r("AI-koppeling (lokale API)", "AI link (local API)", "AI連携（ローカルAPI）"),
        r("Aan: je AI-assistent kan de app bedienen", "On: your AI assistant can control the app", "オン: AIアシスタントがアプリを操作できます"),
        r("Ontkoppelen", "Unlink", "連携解除"),
        r("Koppelcode", "Pairing code", "ペアリングコード"),

        // ── keys (Sleutel; the page on the phone included)
        r("Gebruik alleen een gratis account zonder facturering.", "Only use a free account without billing.",
            "請求設定のない無料アカウントのみ使用してください。"),
        r("Workers AI-token", "Workers AI token", "Workers AIトークン"),
        r("Gemini API-sleutel", "Gemini API key", "Gemini APIキー"),
        r("Cloudflare Free · account-ID", "Cloudflare Free · account ID", "Cloudflare Free · アカウントID"),
        r("Bewaar op de tv", "Save on the TV", "テレビに保存"),
        r("Scan de code opnieuw en controleer de invoer.", "Scan the code again and check your input.",
            "コードをもう一度スキャンし、入力内容を確認してください。"),
        r("Opgeslagen. Zet de functie aan op de tv.", "Saved. Turn the feature on on the TV.", "保存しました。テレビで機能をオンにしてください。"),
        r("Je telefoon moet op hetzelfde wifi-netwerk zitten als de tv.", "Your phone must be on the same Wi-Fi network as the TV.",
            "スマホをテレビと同じWi-Fiネットワークに接続してください。"),
        r("Onbekend", "Unknown", "不明"),
        r("Gamekings op je telefoon", "Gamekings on your phone", "スマホでGamekings"),
        r("Scan binnen 3 minuten. Alleen op je eigen vertrouwde wifi.", "Scan within 3 minutes. Only on your own trusted Wi-Fi.",
            "3分以内にスキャンしてください。自分の信頼できるWi-Fiでのみ使えます。"),
        r("Deze code is verlopen.", "This code has expired.", "このコードは期限切れです。"),
        r("Geen lokaal netwerk", "No local network", "ローカルネットワークがありません"),
        r("Scan op hetzelfde vertrouwde netwerk · geldig voor 3 minuten", "Scan on the same trusted network · valid for 3 minutes",
            "同じ信頼できるネットワークでスキャン · 3分間有効"),
        r("Alleen met een gratis account. Zet daarna de functie aan.", "Free accounts only. Then turn the feature on.",
            "無料アカウントのみ。その後、機能をオンにしてください。"),
        r("Versleutelde opslag niet beschikbaar. Probeer opnieuw. Je gegevens blijven bewaard.",
            "Encrypted storage unavailable. Try again. Your data is kept.",
            "暗号化ストレージを利用できません。もう一度お試しください。データは保持されます。"),
        r("Versleutelde opslag niet beschikbaar. Probeer opnieuw.", "Encrypted storage unavailable. Try again.",
            "暗号化ストレージを利用できません。もう一度お試しください。"),

        // ── ask Gamekings (Vraag)
        r("Stel je vraag aan Riff.", "Ask Riff your question.", "Riffに質問してください。"),
        r("Speel Brievenmaandag", "Play Brievenmaandag", "Brievenmaandagを再生"),
        r("Zoek Zelda", "Search Zelda", "Zeldaを検索"),
        r("Zoek Nerd Culture", "Search Nerd Culture", "Nerd Cultureを検索"),
        r("Wat is nieuw?", "What's new?", "新着は？"),
        r("Wat kan ik verder kijken?", "What can I continue watching?", "続きを見られるものは？"),
        r("Je vraag en openbare afleveringstekst gaan naar Gemini.", "Your question and public episode text go to Gemini.",
            "質問と公開されているエピソード情報がGeminiに送られます。"),
        r("Speel de nieuwste Brievenmaandag", "Play the latest Brievenmaandag", "最新のBrievenmaandagを再生"),
        r("Vraag stellen", "Ask", "質問する"),
        r("Inspreken", "Speak", "音声入力"),
        r("Alleen de vraag gaat naar Gemini. Spraak loopt via je tv.", "Only the question goes to Gemini. Speech runs through your TV.",
            "Geminiに送られるのは質問だけです。音声はテレビで処理されます。"),
        r("Geen spraakinvoer op deze tv.", "No voice input on this TV.", "このテレビには音声入力がありません。"),
        r("Even zoeken…", "Searching…", "検索中…"),
        r("Geen passende actie. Controleer je vraag en sleutel.", "No matching action. Check your question and key.",
            "該当する操作がありません。質問とキーを確認してください。"),
        r("{0} · opent over 5 seconden", "{0} · opens in 5 seconds", "{0} · 5秒後に開きます"),
        r("Terug brengt je terug bij je vraag.", "Back takes you back to your question.", "戻るで質問に戻ります。"),
        r("Geannuleerd", "Cancelled", "キャンセルしました"),
        r("Ongedaan gemaakt", "Undone", "元に戻しました"),

        // ── updates (Onderhoud)
        r("{0} · Geen index ingesteld", "{0} · No index set up", "{0} · インデックス未設定"),
        r("{0} · Controle mislukt", "{0} · Check failed", "{0} · 確認に失敗"),
        r("{0} · Nog niet gecontroleerd", "{0} · Not checked yet", "{0} · 未確認"),
        r("Beschikbaar {0} · {1} · gecheckt {2}", "Available {0} · {1} · checked {2}", "{0}が利用可能 · {1} · {2}に確認"),
        r("Up-to-date · {0} · gecheckt {1}", "Up to date · {0} · checked {1}", "最新 · {0} · {1}に確認"),
        r("Beschikbaar", "Available", "利用可能"),
        r("Beschikbaar {0}", "Available {0}", "{0}が利用可能"),
        r("Up-to-date", "Up to date", "最新"),
        r("{0*} · {1} · gecheckt {2}", "{0*} · {1} · checked {2}", "{0*} · {1} · {2}に確認"),
        r("De download klopt niet (controlegetal). Niets geïnstalleerd.", "The download doesn't match (checksum). Nothing installed.",
            "ダウンロードが一致しません（チェックサム）。何もインストールされていません。"),
        r("Update beschikbaar", "Update available", "アップデートがあります"),
        r("Versie {0}  ·  je hebt {1}  ·  {2}", "Version {0}  ·  you have {1}  ·  {2}", "バージョン{0}  ·  現在{1}  ·  {2}"),
        r("Wat is er nieuw:", "What's new:", "新機能:"),
        r("Android vraagt daarna één keer ‘Installeren’. Je kijkstand blijft staan.",
            "Android then asks ‘Install’ once. Your watch progress stays.",
            "その後、Androidが一度だけ「インストール」を確認します。視聴状況はそのまま残ります。"),
        r("Nu bijwerken", "Update now", "今すぐ更新"),
        r("Je hebt de nieuwste versie al.", "You already have the latest version.", "すでに最新バージョンです。"),
        r("Sta eerst toe dat Gamekings apps mag installeren (net geopend), en probeer dan opnieuw.",
            "First allow Gamekings to install apps (just opened), then try again.",
            "まずGamekingsにアプリのインストールを許可してから（設定画面を開きました）、もう一度お試しください。"),
        r("Update niet geïnstalleerd. Probeer opnieuw via Instellingen.", "Update not installed. Try again via Settings.",
            "アップデートはインストールされませんでした。設定からもう一度お試しください。"),

        // ── index service (Index)
        r("Geen index-dienst ingesteld.", "No index service set up.", "インデックスサービスが設定されていません。"),
        r("Index: {0}", "Index: {0}", "インデックス: {0}"),
        r("Index-dienst antwoordt niet (HTTP {0})", "Index service not responding (HTTP {0})", "インデックスサービスが応答しません (HTTP {0})"),
        r("Index ontbreekt.", "Index missing.", "インデックスがありません。"),
        r("Geen index ingesteld.", "No index set up.", "インデックスが設定されていません。"),
        r("{0} bijgewerkt · {1} verstuurd", "{0} updated · {1} sent", "{0}件更新 · {1}件送信"),
        r("{0*} · {1} mislukt. Probeer opnieuw.", "{0*} · {1} failed. Try again.", "{0*} · {1}件失敗。もう一度お試しください。"),
        r("{0} bijgewerkt · {1} verstuurd · {2} mislukt. Probeer opnieuw.", "{0} updated · {1} sent · {2} failed. Try again.",
            "{0}件更新 · {1}件送信 · {2}件失敗。もう一度お試しください。"),

        // ── actions: messages shown as a toast or panel (Uitvoer)
        r("Het scherm reageert niet.", "The screen isn't responding.", "画面が応答しません。"),
        r("De app staat niet open op de tv.", "The app isn't open on the TV.", "アプリがテレビで開いていません。"),
        r("Geen bruikbare QR-link ontvangen. Probeer opnieuw.", "No usable QR link received. Try again.",
            "有効なQRリンクを受信できませんでした。もう一度お試しください。"),
        r("aan moet aan of uit zijn", "aan must be aan or uit", "aan には aan か uit を指定してください"),
        r("parameter {0} ontbreekt", "parameter {0} is missing", "パラメータ {0} がありません"),
        r("onbekend item {0}", "unknown item {0}", "不明な項目: {0}"),
        r("item moet gk:<id> of yt:<id> zijn", "item must be gk:<id> or yt:<id>", "item は gk:<id> か yt:<id> で指定してください"),
        r("item moet gk:<id> zijn", "item must be gk:<id>", "item は gk:<id> で指定してください"),
        r("onbekende actie {0}", "unknown action {0}", "不明なアクション: {0}"),
        r("actie {0} is niet geïmplementeerd", "action {0} is not implemented", "アクション {0} は未実装です"),
        r("Onbekende dienst", "Unknown service", "不明なサービス"),
        r("onbekend scherm", "unknown screen", "不明な画面"),
        r("onbekend pad", "unknown path", "不明なパス"),
        r("categorie moet een getal zijn", "categorie must be a number", "categorie は数値で指定してください"),
        r("Er speelt niets.", "Nothing is playing.", "再生中のものはありません。"),
        r("Geen zichtbare afspeelsessie.", "No visible playback session.", "表示中の再生セッションがありません。"),
        r("Er staat geen volgende aflevering klaar.", "No next episode is queued.", "次のエピソードはありません。"),
        r("Gamekings is nu niet live.", "Gamekings isn't live right now.", "Gamekingsは現在配信していません。"),
        r("Disqus koppelen komt in 0.2.1", "Linking Disqus comes in 0.2.1", "Disqus連携は0.2.1で対応予定"),
        r("Hiervoor is een sleutel van Disqus nodig, en die is er nog niet.", "This needs a key from Disqus, which isn't there yet.",
            "これにはDisqusのキーが必要ですが、まだありません。"),
        r("Zodra hij er is, werkt deze knop vanzelf, zonder update. Reacties lezen kan nu al.",
            "Once it's there, this button works by itself, without an update. Reading comments already works.",
            "キーが用意されれば、アップデートなしでこのボタンが使えるようになります。コメントの閲覧はすでに可能です。"),
        r("Disqus is gekoppeld", "Disqus is linked", "Disqusと連携済み"),
        r("Je kunt vanaf de tv aanbevelen en reacties omhoog stemmen.", "You can recommend and upvote comments from the TV.",
            "テレビからおすすめやコメントへの高評価ができます。"),
        r("Disqus koppelen", "Link Disqus", "Disqusと連携"),
        r("Scan met je telefoon en log in bij Disqus.", "Scan with your phone and log in to Disqus.", "スマホでスキャンしてDisqusにログインしてください。"),
        r("Daarna kun je vanaf de tv aanbevelen en reacties omhoog stemmen. Typen blijft op je telefoon.",
            "Then you can recommend and upvote comments from the TV. Typing stays on your phone.",
            "その後、テレビからおすすめやコメントへの高評価ができます。文字入力はスマホで行います。"),
        r("De nieuwslezer is niet open.", "The news reader isn't open.", "ニュースリーダーが開いていません。"),
        r("Er is geen artikel open.", "No article is open.", "開いている記事はありません。"),
        r("Geen artikel open.", "No article open.", "開いている記事はありません。"),
        r("speler {0} staat niet op deze tv", "player {0} isn't on this TV", "プレーヤー {0} はこのテレビにありません"),
        r("kies 80 tot 220", "choose 80 to 220", "80〜220を選んでください"),
        r("kies 10, 15 of 30", "choose 10, 15 or 30", "10、15、30から選んでください"),
        r("kies youtube of twitch", "choose youtube or twitch", "youtube か twitch を選んでください"),
        r("Geen YouTube-video open.", "No YouTube video open.", "YouTube動画が開いていません。"),
        r("Alleen op de tv zelf", "Only on the TV itself", "テレビ本体でのみ可能です"),
        r("Scan met je telefoon om de diagnose te openen.", "Scan with your phone to open the diagnostics.", "スマホでスキャンして診断を開きます。"),
        r("Geheimen zijn gemaskeerd. Bewaard op de index-dienst, 7 dagen.", "Secrets are masked. Stored on the index service for 7 days.",
            "機密情報は伏せ字です。インデックスサービスに7日間保存されます。"),
        r("Diagnose bewaard", "Diagnostics saved", "診断を保存しました"),
        r("Op de tv bewaard als:", "Saved on the TV as:", "テレビに保存しました:"),
        r("Koppelen met je AI-assistent", "Pair with your AI assistant", "AIアシスタントと連携"),
        r("Koppelcode: {0}", "Pairing code: {0}", "ペアリングコード: {0}"),
        r("Geldig 10 minuten. De app luistert alleen op je thuisnetwerk (poort {0}).",
            "Valid for 10 minutes. The app only listens on your home network (port {0}).",
            "10分間有効です。アプリはホームネットワーク上でのみ待ち受けます（ポート{0}）。"),
        r("Ontkoppelen kan bij Instellingen → Over deze app.", "You can unlink in Settings → About this app.",
            "連携解除は 設定 → このアプリについて から行えます。"),
    )

    @Volatile private var extra: List<Regel> = emptyList()
    @Volatile private var VAST: Map<String, Regel> = emptyMap()
    @Volatile private var HOOFD: Map<String, Regel> = emptyMap()
    @Volatile private var PATRONEN: List<Patroon> = emptyList()
    init { bouw() }

    private fun bouw() {
        val alle = REGELS + extra
        VAST = alle.filter { !PLEK.containsMatchIn(it.nl) }.associateBy { it.nl }
        HOOFD = VAST.values.associateBy { it.nl.uppercase(NL_LOCALE) }
        PATRONEN = alle.filter { PLEK.containsMatchIn(it.nl) }.map { patroon(it) }.sortedByDescending { it.vast }
    }

    /**
     * Extra entries (nl, en, ja) from outside main: the own build adds `TaalEigen.REGELS` from src/eigen, so private
     * texts never land in main or in the public export. Calling it again with the same list is harmless.
     */
    @Synchronized fun erbij(regels: List<Triple<String, String, String>>) {
        val nieuw = regels.map { Regel(it.first, it.second, it.third) }.filter { r -> extra.none { it.nl == r.nl } }
        if (nieuw.isEmpty()) return
        extra = extra + nieuw
        bouw()
    }
}

/** UI text [tekst] (Dutch, as the app builds it) in language [taal] ("nl", "en", "ja"); unknown text stays as it is. */
fun vertaal(taal: String, tekst: String): String = Taal.vertaal(taal, tekst)
