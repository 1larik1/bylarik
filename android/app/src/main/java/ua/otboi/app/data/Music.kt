package ua.otboi.app.data

import java.net.URLEncoder

/**
 * Музыка из Spotify или YouTube Music вместо мелодии будильника.
 * В Sound.uri хранится "music:" + ссылка на песню, альбом или плейлист.
 * Сама песня играет в том приложении (скачать её нельзя), а если не заиграет — звучит обычная мелодия.
 */
object Music {
    const val PREFIX = "music:"
    const val SPOTIFY = "spotify"
    const val YTM = "ytm"
    const val SPOTIFY_PKG = "com.spotify.music"
    const val YTM_PKG = "com.google.android.apps.youtube.music"

    /** Запасная мелодия, если музыка не заиграла. */
    const val FALLBACK_MELODY = "bl_dawn"

    /** Сколько ждём музыку, прежде чем включить запасную мелодию. */
    const val WAIT_SEC = 20

    data class Link(val app: String, val kind: String, val id: String, val list: String = "", val short: String = "") {
        val pkg: String get() = if (app == SPOTIFY) SPOTIFY_PKG else YTM_PKG

        /** Ссылка для хранения. */
        val url: String
            get() = when {
                short.isNotEmpty() -> short
                app == SPOTIFY -> "https://open.spotify.com/$kind/$id"
                kind == "playlist" -> "https://music.youtube.com/playlist?list=$id"
                list.isNotEmpty() -> "https://music.youtube.com/watch?v=$id&list=$list"
                else -> "https://music.youtube.com/watch?v=$id"
            }

        /** Что открыть, чтобы сразу заиграло: в Spotify — адрес с «:play», в YouTube Music — плеер. */
        val playUri: String
            get() = when {
                short.isNotEmpty() -> short
                app == SPOTIFY -> "spotify:$kind:$id:play"
                kind == "playlist" -> "https://music.youtube.com/watch?list=$id"
                else -> url
            }

        /** Адрес, по которому без входа в аккаунт можно узнать название (oEmbed). */
        val oembed: String
            get() {
                val target = when {
                    app == SPOTIFY -> url
                    kind == "playlist" -> "https://www.youtube.com/playlist?list=$id"
                    else -> "https://www.youtube.com/watch?v=$id"
                }
                val enc = URLEncoder.encode(target, "UTF-8")
                return if (app == SPOTIFY) "https://open.spotify.com/oembed?url=$enc"
                else "https://www.youtube.com/oembed?format=json&url=$enc"
            }

        val soundUri: String get() = PREFIX + url
    }

    fun isMusic(uri: String): Boolean = uri.startsWith(PREFIX)

    fun fromSound(uri: String): Link? = if (isMusic(uri)) parse(uri.removePrefix(PREFIX)) else null

    fun pkg(app: String): String = if (app == SPOTIFY) SPOTIFY_PKG else YTM_PKG

    fun appName(app: String): String = if (app == SPOTIFY) "Spotify" else "YouTube Music"

    private val spotifyWeb =
        Regex("""open\.spotify\.com/(?:intl-[A-Za-z-]+/)?(?:embed/)?(track|album|playlist|artist|episode|show)/([A-Za-z0-9]{8,40})""")
    private val spotifyUri = Regex("""spotify:(track|album|playlist|artist|episode|show):([A-Za-z0-9]{8,40})""")
    private val spotifyShort = Regex("""https?://spotify\.link/[A-Za-z0-9]+""")
    private val ytUrl = Regex("""https?://(?:music\.|www\.|m\.)?youtube\.com/\S*|https?://youtu\.be/\S*""")
    private val ytV = Regex("""[?&]v=([A-Za-z0-9_-]{6,20})""")
    private val ytShort = Regex("""youtu\.be/([A-Za-z0-9_-]{6,20})""")
    private val ytList = Regex("""[?&]list=([A-Za-z0-9_-]{6,64})""")

    /** Найти в тексте ссылку Spotify или YouTube Music (текст «Поделиться» обычно содержит ещё и название). */
    fun parse(text: String): Link? {
        val t = text.trim()
        spotifyWeb.find(t)?.let { return Link(SPOTIFY, it.groupValues[1], it.groupValues[2]) }
        spotifyUri.find(t)?.let { return Link(SPOTIFY, it.groupValues[1], it.groupValues[2]) }
        spotifyShort.find(t)?.let { return Link(SPOTIFY, "link", "", short = it.value) }
        val u = ytUrl.find(t)?.value ?: return null
        val v = ytV.find(u)?.groupValues?.get(1) ?: ytShort.find(u)?.groupValues?.get(1)
        val list = ytList.find(u)?.groupValues?.get(1) ?: ""
        return when {
            v != null -> Link(YTM, "watch", v, list)
            list.isNotEmpty() -> Link(YTM, "playlist", list)
            else -> null
        }
    }

    /** Поиск внутри самого Spotify / YouTube Music. */
    fun searchUri(app: String, query: String): String {
        val q = URLEncoder.encode(query.trim(), "UTF-8").replace("+", "%20")
        return if (app == SPOTIFY) "spotify:search:$q" else "https://music.youtube.com/search?q=$q"
    }

    fun authorFrom(json: String): String = try {
        unescape(org.json.JSONObject(json).optString("author_name")).trim().removeSuffix(" - Topic")
    } catch (_: Exception) {
        ""
    }

    /** Адрес обложки. У YouTube берём широкий кадр без чёрных полос сверху и снизу. */
    fun coverFrom(link: Link, json: String): String {
        if (link.app == YTM && link.kind == "watch") return "https://i.ytimg.com/vi/${link.id}/mqdefault.jpg"
        return try {
            org.json.JSONObject(json).optString("thumbnail_url").replace("/hqdefault.jpg", "/mqdefault.jpg")
                .takeIf { it.startsWith("https://") } ?: ""
        } catch (_: Exception) {
            ""
        }
    }

    private val ogDescription = Regex("""<meta[^>]*property="og:description"[^>]*content="([^"]*)"""")

    /** Исполнитель со страницы песни Spotify: описание вида «Rick Astley · Album · Song · 1987». */
    fun artistFromPage(html: String): String {
        val d = ogDescription.find(html)?.groupValues?.get(1)?.let { unescape(it) } ?: return ""
        val parts = d.split(" · ")
        return if (parts.size >= 2) parts[0].trim().take(80) else ""
    }

    private val entity = Regex("""&#(x?)([0-9A-Fa-f]{1,6});""")

    fun unescape(s: String): String = entity.replace(s) { m ->
        runCatching { String(Character.toChars(m.groupValues[2].toInt(if (m.groupValues[1].isEmpty()) 10 else 16))) }.getOrDefault("")
    }.replace("&quot;", "\"").replace("&lt;", "<").replace("&gt;", ">").replace("&amp;", "&")

    /** Название из ответа oEmbed: «Песня — Исполнитель» (у YouTube убираем « - Topic»). */
    fun titleFrom(app: String, json: String, withAuthor: Boolean = true): String? = try {
        val o = org.json.JSONObject(json)
        val title = unescape(o.optString("title")).trim()
        val author = authorFrom(json)
        when {
            title.isEmpty() -> null
            withAuthor && app == YTM && author.isNotEmpty() && !title.contains(author, ignoreCase = true) -> "$title — $author"
            else -> title
        }
    } catch (_: Exception) {
        null
    }
}
