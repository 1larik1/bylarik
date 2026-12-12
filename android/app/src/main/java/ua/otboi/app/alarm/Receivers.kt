package ua.otboi.app.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import ua.otboi.app.data.Store

/** Срабатывание системного будильника → запускаем службу, которая проверит тревогу. */
class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Scheduler.ACTION_FIRE -> WakeService.start(
                context,
                WakeService.intent(context, WakeService.ACTION_FIRE)
                    .putExtra(WakeService.EXTRA_ALARM, intent.getLongExtra(Scheduler.EXTRA_ALARM, 0L))
                    .putExtra(WakeService.EXTRA_PLANNED, intent.getLongExtra(Scheduler.EXTRA_PLANNED, 0L))
            )
            Snooze.ACTION_CANCEL -> Snooze.cancel(context)
            Scheduler.ACTION_SNOOZE -> Snooze.fired(context).also { WakeService.start(
                context,
                WakeService.intent(context, WakeService.ACTION_RING)
                    .putExtra(WakeService.EXTRA_LABEL, intent.getStringExtra(Scheduler.EXTRA_LABEL))
                    .putExtra(WakeService.EXTRA_REASON, ua.otboi.app.i18n.T.rSnoozed)
                    .putExtra(WakeService.EXTRA_ALARM, intent.getLongExtra(Scheduler.EXTRA_ALARM, Scheduler.TEST_ID))
            ) }
            Scheduler.ACTION_DEADLINE -> WakeService.start(context, WakeService.ACTION_RESUME)
            Scheduler.ACTION_REMIND -> {
                val id = intent.getLongExtra(Scheduler.EXTRA_ALARM, 0L)
                val planned = intent.getLongExtra(Scheduler.EXTRA_PLANNED, 0L)
                Store.alarms.value.firstOrNull { it.id == id }?.let { a ->
                    if (a.enabled && planned > System.currentTimeMillis()) Notifs.reminder(context, a, planned)
                }
                Scheduler.rescheduleAll(context)
            }
            Scheduler.ACTION_SKIP -> {
                val id = intent.getLongExtra(Scheduler.EXTRA_ALARM, 0L)
                val planned = intent.getLongExtra(Scheduler.EXTRA_PLANNED, 0L)
                Notifs.cancelReminder(context, id)
                Store.alarms.value.firstOrNull { it.id == id }?.let { a ->
                    Scheduler.skipNext(context, id, planned)
                    Store.addLog(ua.otboi.app.i18n.T.lSkippedOnce(a.title))
                }
            }
        }
    }
}

/** После перезагрузки, обновления приложения или смены времени — заново ставим будильники. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        Scheduler.rescheduleAll(context)
        Snooze.restore(context)
        val w = Store.waiting.value ?: return
        Scheduler.scheduleDeadline(context, w.deadline)
        WakeService.start(context, WakeService.ACTION_RESUME)
    }
}
