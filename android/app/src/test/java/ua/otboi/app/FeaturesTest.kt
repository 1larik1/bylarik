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
}
