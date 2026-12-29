package ua.otboi.app.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import ua.otboi.app.OtboiApp
import ua.otboi.app.net.Http

/** Песня, альбом или плейлист, который ты добавил: ссылка, название, исполнитель и обложка. */
data class MusicItem(val url: String, val title: String = "", val artist: String = "", val cover: String = "") {
    val link: Music.Link? get() = Music.parse(url)
    val complete: Boolean get() = title.isNotBlank() && cover.isNotBlank()
}

/**
 * «Твоя музыка» в окне выбора звука. Список своих плейлистов Spotify и YouTube Music чужим приложениям
 * не отдают, поэтому музыка попадает сюда через «Поделиться» → bylarik или вставленной ссылкой.
 */
object MusicLibrary {
    private const val AGENT = "Mozilla/5.0 (compatible; bylarik)"

    /** Открыто окно выбора звука: добавленное через «Поделиться» сразу ставим на этот будильник. */
    @Volatile
    var pickers = 0

    /** Ссылка, которую только что прислали через «Поделиться», — для открытого окна выбора. */
    val shared = MutableStateFlow<String?>(null)

    fun find(url: String): MusicItem? = Store.music.value.firstOrNull { it.url == url }

    /** Добавить в начало списка; название и обложку узнаём в фоне. */
    fun add(link: Music.Link, title: String = "") {
        val old = find(link.url) ?: MusicItem(link.url)
        val item = if (old.title.isBlank() && title.isNotBlank()) old.copy(title = title) else old
        Store.putMusic(item, toTop = true)
        if (!item.complete) refresh(link)
    }

    fun refresh(link: Music.Link) {
        OtboiApp.scope.launch(Dispatchers.IO) {
            val loaded = load(link)
            // Пока грузили, запись могли удалить — тогда не возвращаем её.
            val old = find(link.url) ?: return@launch
            Store.putMusic(
                old.copy(
                    title = loaded.title.ifBlank { old.title },
                    artist = loaded.artist.ifBlank { old.artist },
                    cover = loaded.cover.ifBlank { old.cover },
                ),
                toTop = false,
            )
            // Будильники, куда музыку поставили раньше, чем узнали название.
            if (loaded.title.isNotBlank()) {
                Store.alarms.value.filter { it.sound.uri == link.soundUri && it.sound.name.isBlank() }
                    .forEach { Store.upsertAlarm(it.copy(sound = it.sound.copy(name = loaded.title))) }
            }
        }
    }

    /** Название и обложка по ссылке — из открытых данных Spotify и YouTube, без входа в аккаунт. */
    fun load(link: Music.Link): MusicItem {
        val json = text(link.oembed, "application/json")
        val page = if (link.app == Music.SPOTIFY && (link.kind == "track" || link.kind == "album")) text(link.url, "text/html") else ""
        return MusicItem(
            url = link.url,
            title = Music.titleFrom(link.app, json, withAuthor = false) ?: "",
            artist = if (link.app == Music.SPOTIFY) Music.artistFromPage(page) else Music.authorFrom(json),
            cover = Music.coverFrom(link, json),
        )
    }

    private fun text(url: String, accept: String): String =
        runCatching { Http.get(url, AGENT, accept) }.getOrNull()?.takeIf { it.code in 200..299 }?.body ?: ""
}
