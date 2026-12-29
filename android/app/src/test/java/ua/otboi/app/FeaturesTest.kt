package ua.otboi.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import ua.otboi.app.alarm.Melodies
import ua.otboi.app.alarm.Scheduler
import ua.otboi.app.data.Alarm
import ua.otboi.app.data.AlertRule
import ua.otboi.app.data.Days
import ua.otboi.app.data.DismissStyles
import ua.otboi.app.data.Sound
import ua.otboi.app.ui.Palettes
import java.time.ZoneId
import java.time.ZonedDateTime

/** Проверки функций 1.4.1: пропуск звонка, напоминания, мелодии, темы, способы выключения. */
class FeaturesTest {
    private val zone = ZoneId.of("Europe/Kyiv")

    // Вторник, 1 декабря 2026, 22:00
    private val now = ZonedDateTime.of(2026, 12, 1, 22, 0, 0, 0, zone)
    private val weekday = Alarm(1, 7, 30, Days.weekdays, true, AlertRule.AFTER_CLEAR)

    @Test
    fun skipOnce() {
        val next = Scheduler.nextTime(weekday, now)!!
        assertEquals(2, next.dayOfMonth) // среда
        val skipped = weekday.copy(skipAt = next.toInstant().toEpochMilli())
        val after = Scheduler.nextTime(skipped, now)!!
        assertEquals(3, after.dayOfMonth) // четверг — среду пропускаем
        assertNotNull(Scheduler.skipped(skipped, now))
        // Пропуск уже прошёл — ничего не мешает.
        assertNull(Scheduler.skipped(skipped, now.plusDays(2)))
        assertEquals(4, Scheduler.nextTime(skipped, after)!!.dayOfMonth)
    }

    @Test
    fun reminders() {
        assertNull(Scheduler.nextReminder(listOf(weekday), now))
        val r = Scheduler.nextReminder(listOf(weekday.copy(remindMin = 30)), now)!!
        assertEquals(2, r.second.dayOfMonth)
        assertEquals(r.second.toInstant().toEpochMilli() - 30 * 60_000L, r.third)
        // За 8 ч до 07:30 — это 23:30 сегодня: ещё впереди.
        val sleep = Scheduler.nextReminder(listOf(weekday.copy(remindMin = 480)), now)!!
        assertEquals(1, ZonedDateTime.ofInstant(java.time.Instant.ofEpochMilli(sleep.third), zone).dayOfMonth)
        // В 07:10 напоминать за 30 мин про 07:30 уже поздно — берём следующий звонок.
        val late = Scheduler.nextReminder(listOf(weekday.copy(remindMin = 30)), now.withHour(7).withMinute(10).plusDays(1))!!
        assertEquals(3, late.second.dayOfMonth)
    }

    @Test
    fun melodies() {
        assertEquals(8, Sound.melodies.size)
        for (id in Sound.melodies) {
            assertNotEquals("нет файла для $id", 0, Melodies.res(id))
            val s = Sound.melody(id)
            assertEquals(id, s.builtin)
            assertFalse(s.vibrationOnly)
            for (lang in ua.otboi.app.i18n.L.all) {
                val name = lang.melodyName(id)
                assertTrue(name.isNotBlank())
                assertNotEquals(lang.melodyName("unknown"), name)
            }
        }
        assertNull(Sound().builtin)
    }

    @Test
    fun darkThemesOnly() {
        assertEquals(8, Palettes.all.size)
        assertEquals(Palettes.all.size, Palettes.all.map { it.id }.toSet().size)
        assertTrue(Palettes.all.none { it.light })
        assertTrue(Palettes.all.none { it.id == "graphite" || it.id == "light" })
        // Старые темы открываются как «Ночь».
        assertEquals("night", Palettes.byId("light").id)
        for (lang in ua.otboi.app.i18n.L.all) {
            val names = Palettes.all.map { lang.themeName(it.id) }
            assertEquals("${lang.code}: у тем одинаковые названия", names.size, names.toSet().size)
        }
    }

    @Test
    fun dismissStyles() {
        assertEquals(listOf("buttons", "slide", "hold", "math", "shake"), DismissStyles.all)
        assertTrue(DismissStyles.needsScreen("math"))
        assertFalse(DismissStyles.needsScreen("slide"))
        for (lang in ua.otboi.app.i18n.L.all) {
            val names = DismissStyles.all.map { lang.dismissName(it) }
            assertEquals(names.size, names.toSet().size)
            DismissStyles.all.forEach { assertTrue(lang.dismissDesc(it).isNotBlank()) }
        }
    }

    @Test
    fun voicePhrases() {
        for (lang in ua.otboi.app.i18n.L.all) {
            assertTrue(lang.vGreeting(7).isNotBlank())
            assertTrue(lang.vNow("07:30").contains("07:30"))
            assertEquals(lang.vTemp(3), lang.vTemp(3))
            assertNotEquals(lang.vTemp(3), lang.vTemp(-3))
            assertTrue(lang.vWeather(lang.vTemp(-2), lang.vTemp(-6), "snow").contains("snow"))
            assertTrue(lang.vNote("keys").contains("keys"))
        }
        assertEquals("плюс 3", ua.otboi.app.i18n.Ru.vTemp(3))
        assertEquals("мінус 5", ua.otboi.app.i18n.Uk.vTemp(-5))
        assertEquals("minus 1 degree", ua.otboi.app.i18n.En.vTemp(-1))
    }

    @Test
    fun timerAndStopwatch() {
        val f = ua.otboi.app.alarm.ClockFmt
        assertEquals("05:00", f.timer(5 * 60_000L))
        assertEquals("00:01", f.timer(1L)) // округляем вверх: 0:00 — только в момент звонка
        assertEquals("00:00", f.timer(0L))
        assertEquals("1:02:03", f.timer((3600 + 2 * 60 + 3) * 1000L))
        assertEquals("00:41.27", f.stopwatch(41_270L))
        assertEquals("1:00:00.05", f.stopwatch(3_600_050L))

        val t = ua.otboi.app.alarm.TimerState(setMs = 60_000L, totalMs = 60_000L, endAt = 1_000_000L)
        assertTrue(t.running)
        assertEquals(30_000L, t.left(970_000L))
        assertEquals(0L, t.left(2_000_000L))
        val p = t.copy(endAt = 0L, remainingMs = 12_000L)
        assertTrue(p.paused)
        assertEquals(12_000L, p.left(5L))
        assertTrue(ua.otboi.app.alarm.TimerState().idle)

        val sw = ua.otboi.app.alarm.StopwatchState(startedAt = 0L, accumulated = 9_000L, laps = listOf(2_000L, 5_000L, 9_000L))
        assertEquals(listOf(2_000L, 3_000L, 4_000L), sw.lapDurations)
        assertEquals(9_000L, sw.elapsed(123L))
        val running = sw.copy(startedAt = 100L)
        assertEquals(9_500L, running.elapsed(600L))

        for (lang in ua.otboi.app.i18n.L.all) {
            assertTrue(lang.plusMin(1).contains("1"))
            assertTrue(lang.timerDone("05:00").contains("05:00"))
            assertTrue(lang.lapN(3).contains("3"))
        }
    }

    @Test
    fun worldClock() {
        val all = ua.otboi.app.data.Cities.all
        assertEquals(all.size, all.map { it.id }.toSet().size)
        assertTrue(all.size >= 50)
        for (c in all) {
            // Пояс существует в базе Java, у каждого города есть флаг из двух букв.
            ZoneId.of(c.zone)
            assertEquals(2, c.country.length)
            assertEquals(4, c.flag.length) // два суррогатных символа на букву
            assertTrue(c.en.isNotBlank() && c.uk.isNotBlank() && c.ru.isNotBlank())
        }
        val kyiv = ua.otboi.app.data.Cities.byId("kyiv")!!
        assertEquals("\uD83C\uDDFA\uD83C\uDDE6", kyiv.flag)
        assertTrue(ua.otboi.app.data.Cities.byId("tokyo")!!.matches("Tok"))
        assertTrue(ua.otboi.app.data.Cities.byId("tokyo")!!.matches("токи"))
        assertTrue(ua.otboi.app.data.Cities.byId("tokyo")!!.matches("Токіо"))
        assertFalse(ua.otboi.app.data.Cities.byId("tokyo")!!.matches("лондон"))
        ua.otboi.app.data.Cities.suggestions.forEach { assertNotNull(ua.otboi.app.data.Cities.byId(it)) }

        assertEquals("0", ua.otboi.app.data.Cities.offsetLabel(0))
        assertEquals("+7", ua.otboi.app.data.Cities.offsetLabel(420))
        assertEquals("−7", ua.otboi.app.data.Cities.offsetLabel(-420))
        assertEquals("+3:30", ua.otboi.app.data.Cities.offsetLabel(210))

        // Зимой: Киев UTC+2, Токио UTC+9, Нью-Йорк UTC−5.
        val now = ZonedDateTime.of(2026, 12, 8, 22, 30, 0, 0, ZoneId.of("Europe/Kiev"))
        val tokyo = ua.otboi.app.data.Cities.byId("tokyo")!!
        val ny = ua.otboi.app.data.Cities.byId("newyork")!!
        val delhi = ua.otboi.app.data.Cities.byId("delhi")!!
        assertEquals(420, ua.otboi.app.data.Cities.offsetMinutes(tokyo, now))
        assertEquals(1, ua.otboi.app.data.Cities.dayDiff(tokyo, now))
        assertEquals(-420, ua.otboi.app.data.Cities.offsetMinutes(ny, now))
        assertEquals(0, ua.otboi.app.data.Cities.dayDiff(ny, now))
        assertEquals(210, ua.otboi.app.data.Cities.offsetMinutes(delhi, now))
        assertEquals(-1, ua.otboi.app.data.Cities.dayDiff(ny, now.withHour(3)))

        for (lang in ua.otboi.app.i18n.L.all) {
            assertTrue(lang.worldOffset("+7").contains("+7"))
            assertNotEquals(lang.worldDay(1), lang.worldDay(0))
            assertNotEquals(lang.worldDay(-1), lang.worldDay(0))
            assertTrue(lang.wcHint(30).contains("30"))
            assertNotEquals(lang.wcToggle, lang.menuWakeCheck)
        }
    }

    @Test
    fun wakeCheckSettings() {
        val d = ua.otboi.app.data.AppSettings()
        assertFalse(d.wakeCheck)
        assertEquals(3, d.wakeCheckMin)
        assertEquals(60, d.wakeCheckSec)
        assertTrue(d.worldCities.isEmpty())
        assertEquals(3, ua.otboi.app.alarm.WakeCheck.MAX_ROUNDS)
    }

    @Test
    fun musicLinks() {
        val M = ua.otboi.app.data.Music
        // Spotify: ссылка из «Поделиться», с intl-префиксом, адрес spotify:, короткая ссылка.
        val t = M.parse("Check this out https://open.spotify.com/track/4uLU6hMCjMI75M1A2tKUQC?si=abc123")!!
        assertEquals(M.SPOTIFY, t.app)
        assertEquals("track", t.kind)
        assertEquals("4uLU6hMCjMI75M1A2tKUQC", t.id)
        assertEquals("https://open.spotify.com/track/4uLU6hMCjMI75M1A2tKUQC", t.url)
        assertEquals("spotify:track:4uLU6hMCjMI75M1A2tKUQC:play", t.playUri)
        assertEquals(M.SPOTIFY_PKG, t.pkg)
        assertTrue(t.oembed.startsWith("https://open.spotify.com/oembed?url=https%3A%2F%2Fopen.spotify.com%2Ftrack%2F"))
        val p = M.parse("https://open.spotify.com/intl-ru/playlist/37i9dQZF1DXcBWIGoYBM5M")!!
        assertEquals("playlist", p.kind)
        assertEquals("37i9dQZF1DXcBWIGoYBM5M", p.id)
        assertEquals("album", M.parse("spotify:album:0sNOF9WDwhWunNAHPD3Baj")!!.kind)
        val sh = M.parse("https://spotify.link/AbCdEf123")!!
        assertEquals(M.SPOTIFY, sh.app)
        assertEquals("https://spotify.link/AbCdEf123", sh.playUri)

        // YouTube Music: песня, песня в плейлисте, плейлист, youtu.be.
        val y = M.parse("https://music.youtube.com/watch?v=dQw4w9WgXcQ&si=xyz")!!
        assertEquals(M.YTM, y.app)
        assertEquals("watch", y.kind)
        assertEquals("dQw4w9WgXcQ", y.id)
        assertEquals("https://music.youtube.com/watch?v=dQw4w9WgXcQ", y.playUri)
        assertEquals(M.YTM_PKG, y.pkg)
        val yl = M.parse("https://music.youtube.com/watch?v=dQw4w9WgXcQ&list=RDAMVMdQw4w9WgXcQ")!!
        assertEquals("RDAMVMdQw4w9WgXcQ", yl.list)
        assertEquals("https://music.youtube.com/watch?v=dQw4w9WgXcQ&list=RDAMVMdQw4w9WgXcQ", yl.url)
        val pl = M.parse("https://music.youtube.com/playlist?list=PLx0sYbCqOb8TBPRdmBHs5Iftvv9TPboYG&si=1")!!
        assertEquals("playlist", pl.kind)
        assertEquals("https://music.youtube.com/watch?list=PLx0sYbCqOb8TBPRdmBHs5Iftvv9TPboYG", pl.playUri)
        assertTrue(pl.oembed.contains("youtube.com%2Fplaylist%3Flist%3D"))
        assertEquals("dQw4w9WgXcQ", M.parse("https://youtu.be/dQw4w9WgXcQ?si=1")!!.id)

        // Не ссылки.
        assertNull(M.parse("просто текст"))
        assertNull(M.parse("https://music.youtube.com/browse/xyz"))
        assertNull(M.parse("https://example.com/track/123"))

        // Хранение в звуке будильника и обратно.
        val snd = ua.otboi.app.data.Sound(uri = t.soundUri)
        assertTrue(M.isMusic(snd.uri))
        assertEquals(t, snd.music)
        assertEquals("Spotify", snd.displayName)
        assertEquals("Song", ua.otboi.app.data.Sound(uri = y.soundUri, name = "Song").displayName)
        assertNull(ua.otboi.app.data.Sound.melody("bl_dawn").music)
        assertEquals(y, M.fromSound(y.soundUri))

        // Название из oEmbed.
        assertEquals("Never Gonna Give You Up — Rick Astley",
            M.titleFrom(M.YTM, """{"title":"Never Gonna Give You Up","author_name":"Rick Astley - Topic"}"""))
        assertEquals("Bohemian Rhapsody", M.titleFrom(M.SPOTIFY, """{"title":"Bohemian Rhapsody"}"""))
        assertNull(M.titleFrom(M.SPOTIFY, "not json"))

        for (lang in ua.otboi.app.i18n.L.all) {
            assertTrue(lang.musicNote(M.WAIT_SEC).contains(M.WAIT_SEC.toString()))
            assertNotEquals(lang.musicKind("track"), lang.musicKind("playlist"))
        }
    }

    @Test
    fun widgetStylesAndSnooze() {
        val W = ua.otboi.app.widget.Widgets
        assertEquals(listOf("rect", "round", "big", "line", "alarm"), W.styles)
        assertEquals("rect", W.styleOf("something-old"))
        assertEquals("line", W.styleOf("line"))
        for (lang in ua.otboi.app.i18n.L.all) {
            // У каждого вида своё название, подсказка — у всех, кроме обычного.
            assertEquals(W.styles.size, W.styles.map { lang.shapeName(it) }.toSet().size)
            assertNull(lang.widgetStyleHint("rect"))
            W.styles.drop(1).forEach { assertNotNull(lang.widgetStyleHint(it)) }
            assertTrue(lang.snoozedLine("07:30", "4:12").contains("4:12"))
            assertTrue(lang.nSnoozedUntil("07:35").contains("07:35"))
        }
        val z = ua.otboi.app.data.Snoozed(123L, "07:30", 5L)
        assertEquals(z, z.copy())
    }

    @Test
    fun musicLibrary() {
        val M = ua.otboi.app.data.Music
        val t = M.parse("https://open.spotify.com/track/4uLU6hMCjMI75M1A2tKUQC")!!
        val y = M.parse("https://music.youtube.com/watch?v=dQw4w9WgXcQ")!!
        val pl = M.parse("https://music.youtube.com/playlist?list=PLx0sYbCqOb8TBPRdmBHs5Iftvv9TPboYG")!!

        // Обложки: у YouTube — без чёрных полос, чужие и не https адреса не берём.
        assertEquals("https://i.scdn.co/image/abc", M.coverFrom(t, """{"thumbnail_url":"https://i.scdn.co/image/abc"}"""))
        assertEquals("", M.coverFrom(t, """{"thumbnail_url":"http://i.scdn.co/image/abc"}"""))
        assertEquals("", M.coverFrom(t, "not json"))
        assertEquals("https://i.ytimg.com/vi/dQw4w9WgXcQ/mqdefault.jpg", M.coverFrom(y, ""))
        assertEquals("https://i.ytimg.com/vi/xyz/mqdefault.jpg", M.coverFrom(pl, """{"thumbnail_url":"https://i.ytimg.com/vi/xyz/hqdefault.jpg"}"""))

        // Исполнитель и символы вроде &#x2F;.
        assertEquals("Rick Astley", M.artistFromPage("""<meta property="og:description" content="Rick Astley · Whenever You Need Somebody · Song · 1987"/>"""))
        assertEquals("AC/DC & Co", M.artistFromPage("""<meta property="og:description" content="AC&#x2F;DC &amp; Co · Song · 1980"/>"""))
        assertEquals("", M.artistFromPage("<html></html>"))
        assertEquals("тик ток / тт", M.unescape("тик ток &#x2F; тт"))
        assertEquals("Rick Astley", M.authorFrom("""{"author_name":"Rick Astley - Topic"}"""))
        assertEquals("Song", M.titleFrom(M.YTM, """{"title":"Song","author_name":"Rick Astley - Topic"}""", withAuthor = false))

        // Поиск открываем в самом приложении.
        assertEquals("spotify:search:game%20over", M.searchUri(M.SPOTIFY, " game over "))
        assertEquals("https://music.youtube.com/search?q=game%20over", M.searchUri(M.YTM, "game over"))

        // Список сохраняется и читается; мусор пропускаем.
        val S = ua.otboi.app.data.Store
        val a = ua.otboi.app.data.MusicItem(t.url, "Песня «А»", "Кто-то", "https://i.scdn.co/image/abc")
        val b = ua.otboi.app.data.MusicItem(y.url, "Clip")
        assertEquals(listOf(a, b), S.parseMusic(S.musicJson(listOf(a, b, ua.otboi.app.data.MusicItem("https://example.com/1", "x")))))
        assertTrue(S.parseMusic(null).isEmpty())
        assertTrue(a.complete)
        assertFalse(b.complete)

        // Новое — сверху, повтор не дублируется, обновление названия места не меняет.
        S.putMusic(a, toTop = true)
        S.putMusic(b, toTop = true)
        S.putMusic(a.copy(title = "Новое имя"), toTop = false)
        assertEquals(listOf(y.url, t.url), S.music.value.map { it.url })
        assertEquals("Новое имя", ua.otboi.app.data.Sound(uri = t.soundUri).displayName)
        S.putMusic(a, toTop = true)
        assertEquals(listOf(t.url, y.url), S.music.value.map { it.url })
        S.removeMusic(t.url)
        S.removeMusic(y.url)
        assertTrue(S.music.value.isEmpty())
        assertEquals("Spotify", ua.otboi.app.data.Sound(uri = t.soundUri).displayName)
    }
}
