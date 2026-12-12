package ua.otboi.app.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import ua.otboi.app.data.Alarm
import ua.otboi.app.data.Store
import ua.otboi.app.ui.MainActivity
import java.time.ZonedDateTime

/** Ставит системные будильники (AlarmManager.setAlarmClock — срабатывают даже в глубоком сне). */
object Scheduler {
    const val ACTION_FIRE = "ua.otboi.app.alarm.FIRE"
    const val ACTION_SNOOZE = "ua.otboi.app.alarm.SNOOZE"
    const val ACTION_DEADLINE = "ua.otboi.app.alarm.DEADLINE"
    const val ACTION_REMIND = "ua.otboi.app.alarm.REMIND"
    const val ACTION_SKIP = "ua.otboi.app.alarm.SKIP"
    const val EXTRA_ALARM = "alarmId"
    const val EXTRA_PLANNED = "planned"
    const val EXTRA_LABEL = "label"
    const val TEST_ID = -1L

    private const val RC_NEXT = 1
    private const val RC_DEADLINE = 2
    private const val RC_SNOOZE = 3
    private const val RC_TEST = 4
    private const val RC_REMIND = 5

    /** Ближайшее время срабатывания будильника после now (или null, если выключен). skip — учитывать «пропустить один раз». */
    fun nextTime(alarm: Alarm, now: ZonedDateTime, skip: Boolean = true): ZonedDateTime? {
        if (!alarm.enabled) return null
        val base = now.withHour(alarm.hour).withMinute(alarm.minute).withSecond(0).withNano(0)
        for (i in 0..8) {
            val c = base.plusDays(i.toLong())
            if (!c.isAfter(now)) continue
            if (alarm.days.isNotEmpty() && c.dayOfWeek.value !in alarm.days) continue
            if (skip && alarm.skipAt > 0L && c.toInstant().toEpochMilli() == alarm.skipAt) continue
            return c
        }
        return null
    }

    /** Звонок, который будет пропущен (если пропуск ещё впереди). */
    fun skipped(alarm: Alarm, now: ZonedDateTime): ZonedDateTime? {
        if (alarm.skipAt <= 0L) return null
        val n = nextTime(alarm, now, skip = false) ?: return null
        return if (n.toInstant().toEpochMilli() == alarm.skipAt) n else null
    }

    /** Пропустить ближайший звонок. Разовый будильник просто выключается. */
    fun skipNext(ctx: Context, alarmId: Long, planned: Long = 0L) {
        val a = Store.alarms.value.firstOrNull { it.id == alarmId } ?: return
        val at = if (planned > 0L) planned else nextTime(a, ZonedDateTime.now())?.toInstant()?.toEpochMilli() ?: return
        Store.upsertAlarm(if (a.days.isEmpty()) a.copy(enabled = false, skipAt = 0L) else a.copy(skipAt = at))
        rescheduleAll(ctx)
    }

    /** Ближайшее напоминание: (будильник, когда звонит, когда напомнить). */
    fun nextReminder(alarms: List<Alarm>, now: ZonedDateTime): Triple<Alarm, ZonedDateTime, Long>? {
        val nowMs = now.toInstant().toEpochMilli()
        return alarms.filter { it.remindMin > 0 }.mapNotNull { a ->
            var t = nextTime(a, now) ?: return@mapNotNull null
            var at = t.toInstant().toEpochMilli() - a.remindMin * 60_000L
            // Напоминать уже поздно — берём следующий звонок этого будильника.
            if (at <= nowMs) {
                t = nextTime(a, t) ?: return@mapNotNull null
                at = t.toInstant().toEpochMilli() - a.remindMin * 60_000L
            }
            Triple(a, t, at)
        }.minByOrNull { it.third }
    }

    fun next(alarms: List<Alarm>, now: ZonedDateTime): Pair<Alarm, ZonedDateTime>? =
        alarms.mapNotNull { a -> nextTime(a, now)?.let { a to it } }.minByOrNull { it.second.toInstant() }

    private fun receiver(ctx: Context, action: String): Intent =
        Intent(ctx, AlarmReceiver::class.java).setAction(action)

    private fun pending(ctx: Context, code: Int, intent: Intent): PendingIntent =
        PendingIntent.getBroadcast(ctx, code, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

    fun rescheduleAll(ctx: Context) {
        // Ближайший будильник мог смениться (например, этот только что сработал).
        ua.otboi.app.widget.Widgets.update(ctx)
        val am = ctx.getSystemService(AlarmManager::class.java) ?: return
        scheduleReminder(ctx, am)
        val n = next(Store.alarms.value, ZonedDateTime.now())
        if (n == null) {
            am.cancel(pending(ctx, RC_NEXT, receiver(ctx, ACTION_FIRE)))
            return
        }
        val at = n.second.toInstant().toEpochMilli()
        val intent = receiver(ctx, ACTION_FIRE)
            .putExtra(EXTRA_ALARM, n.first.id)
            .putExtra(EXTRA_PLANNED, at)
        setClock(ctx, am, at, pending(ctx, RC_NEXT, intent))
    }

    /** Напоминание заранее — обычный точный будильник Android, без значка будильника в строке состояния. */
    private fun scheduleReminder(ctx: Context, am: AlarmManager) {
        val r = nextReminder(Store.alarms.value, ZonedDateTime.now())
        if (r == null) {
            am.cancel(pending(ctx, RC_REMIND, receiver(ctx, ACTION_REMIND)))
            return
        }
        val op = pending(
            ctx, RC_REMIND,
            receiver(ctx, ACTION_REMIND)
                .putExtra(EXTRA_ALARM, r.first.id)
                .putExtra(EXTRA_PLANNED, r.second.toInstant().toEpochMilli()),
        )
        try {
            if (Build.VERSION.SDK_INT >= 31 && !am.canScheduleExactAlarms()) {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, r.third, op)
            } else {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, r.third, op)
            }
        } catch (_: SecurityException) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, r.third, op)
        }
    }

    fun scheduleDeadline(ctx: Context, at: Long) {
        val am = ctx.getSystemService(AlarmManager::class.java) ?: return
        setClock(ctx, am, at, pending(ctx, RC_DEADLINE, receiver(ctx, ACTION_DEADLINE)))
    }

    fun cancelDeadline(ctx: Context) {
        val am = ctx.getSystemService(AlarmManager::class.java) ?: return
        am.cancel(pending(ctx, RC_DEADLINE, receiver(ctx, ACTION_DEADLINE)))
    }

    fun scheduleSnooze(ctx: Context, at: Long, label: String, alarmId: Long) {
        val am = ctx.getSystemService(AlarmManager::class.java) ?: return
        val intent = receiver(ctx, ACTION_SNOOZE).putExtra(EXTRA_LABEL, label).putExtra(EXTRA_ALARM, alarmId)
        setClock(ctx, am, at, pending(ctx, RC_SNOOZE, intent))
    }

    fun cancelSnooze(ctx: Context) {
        val am = ctx.getSystemService(AlarmManager::class.java) ?: return
        am.cancel(pending(ctx, RC_SNOOZE, receiver(ctx, ACTION_SNOOZE)))
    }

    /** Снять все системные будильники приложения (перед удалением). */
    fun cancelAll(ctx: Context) {
        val am = ctx.getSystemService(AlarmManager::class.java) ?: return
        for ((code, action) in listOf(
            RC_NEXT to ACTION_FIRE, RC_DEADLINE to ACTION_DEADLINE, RC_SNOOZE to ACTION_SNOOZE,
            RC_TEST to ACTION_FIRE, RC_REMIND to ACTION_REMIND,
        )) {
            try {
                am.cancel(pending(ctx, code, receiver(ctx, action)))
            } catch (_: Exception) {
            }
        }
    }

    /** Тест: через минуту сработает будильник с правилом «после отбоя» — вся цепочка как по-настоящему. */
    fun scheduleTest(ctx: Context): Long {
        val at = System.currentTimeMillis() + 60_000L
        val am = ctx.getSystemService(AlarmManager::class.java) ?: return at
        val intent = receiver(ctx, ACTION_FIRE).putExtra(EXTRA_ALARM, TEST_ID).putExtra(EXTRA_PLANNED, at)
        setClock(ctx, am, at, pending(ctx, RC_TEST, intent))
        return at
    }

    private fun setClock(ctx: Context, am: AlarmManager, at: Long, op: PendingIntent) {
        val show = PendingIntent.getActivity(
            ctx, 9, Intent(ctx, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        try {
            if (Build.VERSION.SDK_INT >= 31 && !am.canScheduleExactAlarms()) {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, op)
                return
            }
            am.setAlarmClock(AlarmManager.AlarmClockInfo(at, show), op)
        } catch (e: SecurityException) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, op)
        }
    }
}
