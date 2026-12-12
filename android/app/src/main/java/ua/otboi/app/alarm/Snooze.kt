package ua.otboi.app.alarm

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import ua.otboi.app.R
import ua.otboi.app.data.Fmt
import ua.otboi.app.data.Snoozed
import ua.otboi.app.data.Store
import ua.otboi.app.i18n.T
import ua.otboi.app.ui.MainActivity

/**
 * Отложенный будильник: помним, когда он зазвонит, показываем это на главном экране, в виджете
 * и в уведомлении (с обратным отсчётом и кнопкой «Выключить»), а после перезагрузки ставим заново.
 */
object Snooze {
    const val ACTION_CANCEL = "ua.otboi.app.snooze.CANCEL"
    private const val NOTIF_ID = 77

    /** Отложенный, который ещё не зазвонил (или null). */
    fun active(now: Long = System.currentTimeMillis()): Snoozed? =
        Store.snoozed.value?.takeIf { it.at > now - 60_000L }

    fun start(ctx: Context, at: Long, label: String, alarmId: Long) {
        val s = Snoozed(at, label, alarmId)
        Store.setSnoozed(s)
        Scheduler.scheduleSnooze(ctx, at, label, alarmId)
        notify(ctx, s)
    }

    /** Отложенный зазвонил — больше не показываем. */
    fun fired(ctx: Context) {
        Store.setSnoozed(null)
        removeNotif(ctx)
    }

    /** «Выключить» отложенный: снять будильник и убрать отовсюду. */
    fun cancel(ctx: Context) {
        val s = Store.snoozed.value
        Scheduler.cancelSnooze(ctx)
        Store.setSnoozed(null)
        removeNotif(ctx)
        if (s != null) Store.addLog(T.lSnoozeOff(s.label))
    }

    /** После перезагрузки: поставить заново; если время прошло совсем недавно — звонить сейчас. */
    fun restore(ctx: Context) {
        val s = Store.snoozed.value ?: return
        val now = System.currentTimeMillis()
        when {
            s.at > now -> {
                Scheduler.scheduleSnooze(ctx, s.at, s.label, s.alarmId)
                notify(ctx, s)
            }
            now - s.at < 30 * 60_000L -> {
                fired(ctx)
                WakeService.start(
                    ctx,
                    WakeService.intent(ctx, WakeService.ACTION_RING)
                        .putExtra(WakeService.EXTRA_LABEL, s.label)
                        .putExtra(WakeService.EXTRA_REASON, T.rSnoozed)
                        .putExtra(WakeService.EXTRA_ALARM, s.alarmId),
                )
            }
            else -> fired(ctx)
        }
    }

    private fun notify(ctx: Context, s: Snoozed) {
        val cancel = PendingIntent.getBroadcast(
            ctx, 77,
            Intent(ctx, AlarmReceiver::class.java).setAction(ACTION_CANCEL),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val open = PendingIntent.getActivity(
            ctx, 78,
            Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val left = s.at - System.currentTimeMillis()
        val n = NotificationCompat.Builder(ctx, Notifs.CH_WAIT)
            .setSmallIcon(R.drawable.ic_notif)
            .setColor(ua.otboi.app.ui.Palettes.byId(Store.settings.value.themeId).accent.toInt())
            .setContentTitle(T.nSnoozedUntil(Fmt.hm(s.at)))
            .setContentText(T.nSnoozedOf(s.label))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setWhen(s.at)
            .setShowWhen(true)
            .setUsesChronometer(true)
            .setChronometerCountDown(true)
            .setTimeoutAfter((left + 2 * 60_000L).coerceAtLeast(60_000L))
            .setContentIntent(open)
            .addAction(0, T.snoozeOffShort, cancel)
            .build()
        try {
            ctx.getSystemService(NotificationManager::class.java)?.notify(NOTIF_ID, n)
        } catch (_: SecurityException) {
        }
    }

    private fun removeNotif(ctx: Context) {
        ctx.getSystemService(NotificationManager::class.java)?.cancel(NOTIF_ID)
    }
}
