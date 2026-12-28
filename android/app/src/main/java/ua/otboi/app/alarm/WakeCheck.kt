package ua.otboi.app.alarm

import android.app.AlarmManager
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import ua.otboi.app.R
import ua.otboi.app.data.Fmt
import ua.otboi.app.data.Sound
import ua.otboi.app.data.Store
import ua.otboi.app.i18n.T
import ua.otboi.app.ui.RingActivity

/**
 * Контроль подъёма. После «Выключить» через N минут спрашиваем «Ты встал?».
 * Не ответил за M секунд — будильник звонит снова. Не больше трёх раз подряд за одно утро.
 */
object WakeCheck {
    const val ACTION_DUE = "ua.otboi.app.wakecheck.DUE"
    const val EXTRA_ALARM = "alarmId"
    const val EXTRA_LABEL = "label"
    private const val RC = 70
    const val MAX_ROUNDS = 3

    private fun prefs(ctx: Context) = ctx.applicationContext.getSharedPreferences("otboi_wakecheck", Context.MODE_PRIVATE)

    private fun op(ctx: Context, alarmId: Long = 0L, label: String = ""): PendingIntent = PendingIntent.getBroadcast(
        ctx, RC,
        Intent(ctx, ClockReceiver::class.java).setAction(ACTION_DUE)
            .putExtra(EXTRA_ALARM, alarmId).putExtra(EXTRA_LABEL, label),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    /** Новый будильник (а не повторный звонок) — счёт раундов сначала, старая проверка не нужна. */
    fun reset(ctx: Context) {
        prefs(ctx).edit().putInt("round", 0).apply()
        cancel(ctx)
    }

    fun cancel(ctx: Context) {
        ctx.getSystemService(AlarmManager::class.java)?.cancel(op(ctx))
    }

    /** Будильник выключили: если контроль включён — запланировать вопрос. */
    fun afterDismiss(ctx: Context, alarmId: Long, label: String) {
        val s = Store.settings.value
        if (!s.wakeCheck) return
        val p = prefs(ctx)
        val round = p.getInt("round", 0)
        if (round >= MAX_ROUNDS) {
            p.edit().putInt("round", 0).apply()
            return
        }
        p.edit().putInt("round", round + 1).apply()
        val at = System.currentTimeMillis() + s.wakeCheckMin * 60_000L
        val am = ctx.getSystemService(AlarmManager::class.java) ?: return
        val pi = op(ctx, alarmId, label)
        try {
            if (Build.VERSION.SDK_INT >= 31 && !am.canScheduleExactAlarms()) {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
            } else {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
            }
        } catch (_: SecurityException) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        }
        Store.addLog(T.wcLogScheduled(Fmt.hm(at)))
    }

    /** Встал — дальше не спрашиваем. */
    fun confirmed(ctx: Context) {
        prefs(ctx).edit().putInt("round", 0).apply()
        Store.addLog(T.wcLogOk(Fmt.hm(System.currentTimeMillis())))
    }
}

/** Что сейчас спрашиваем: до какого времени ждём ответ. */
data class WakeCheckInfo(val deadline: Long, val totalMs: Long, val label: String)

/** Экран «Ты встал?» с вибрацией; без ответа — снова будильник. */
class WakeCheckService : Service() {
    companion object {
        const val ACTION_SHOW = "ua.otboi.app.wakecheck.SHOW"
        const val ACTION_OK = "ua.otboi.app.wakecheck.OK"
        const val ACTION_AGAIN = "ua.otboi.app.wakecheck.AGAIN"
        private const val ID = 7_010
        private const val ID_AGAIN = 7_011

        val pending = MutableStateFlow<WakeCheckInfo?>(null)

        fun show(ctx: Context, alarmId: Long, label: String) {
            try {
                ContextCompat.startForegroundService(
                    ctx,
                    Intent(ctx, WakeCheckService::class.java).setAction(ACTION_SHOW)
                        .putExtra(WakeCheck.EXTRA_ALARM, alarmId).putExtra(WakeCheck.EXTRA_LABEL, label),
                )
            } catch (e: Exception) {
                Store.addLog(T.lStartFail(e.javaClass.simpleName))
            }
        }

        fun confirm(ctx: Context) {
            try {
                ctx.startService(Intent(ctx, WakeCheckService::class.java).setAction(ACTION_OK))
            } catch (_: Exception) {
                pending.value = null
            }
        }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var job: Job? = null
    private var buzz: Ringer? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var fgId = ID
    private val guard = RingGuard(this, scope) { reshow() }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_SHOW -> start(
                intent.getLongExtra(WakeCheck.EXTRA_ALARM, Scheduler.TEST_ID),
                intent.getStringExtra(WakeCheck.EXTRA_LABEL) ?: Fmt.hm(System.currentTimeMillis()),
            )
            ACTION_OK -> {
                if (pending.value != null) WakeCheck.confirmed(this)
                stop()
            }
            ACTION_AGAIN -> if (pending.value != null) reshow() else stopSelf()
            else -> stop()
        }
        return START_NOT_STICKY
    }

    /** Экран «Ты встал?» закрыли или уведомление смахнули, а ответа нет — показываем снова. */
    private fun reshow() {
        val info = pending.value ?: return
        val old = fgId
        fgId = if (old == ID) ID_AGAIN else ID
        show(info)
        getSystemService(NotificationManager::class.java)?.cancel(old)
    }

    private fun screen(): Intent = Intent(this, RingActivity::class.java).putExtra(RingActivity.EXTRA_CHECK, true)

    private fun show(info: WakeCheckInfo) {
        val full = PendingIntent.getActivity(
            this, 130, screen().addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_USER_ACTION),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val ok = PendingIntent.getService(
            this, 131, Intent(this, WakeCheckService::class.java).setAction(ACTION_OK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val again = PendingIntent.getService(
            this, 132, Intent(this, WakeCheckService::class.java).setAction(ACTION_AGAIN),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val left = (info.deadline - System.currentTimeMillis()).coerceAtLeast(1_000L)
        val n = NotificationCompat.Builder(this, Notifs.CH_RING)
            .setSmallIcon(R.drawable.ic_notif)
            .setColor(ua.otboi.app.ui.Palettes.byId(Store.settings.value.themeId).accent.toInt())
            .setContentTitle(T.wcTitle)
            .setContentText(T.wcHint(((left + 999) / 1000).toInt()))
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setFullScreenIntent(full, true)
            .setContentIntent(full)
            .setDeleteIntent(again)
            .addAction(0, T.wcButton, ok)
            .build()
        val type = if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0
        try {
            ServiceCompat.startForeground(this, fgId, n, type)
        } catch (e: Exception) {
            Store.addLog(T.lServiceError(e.javaClass.simpleName))
        }
    }

    private fun start(alarmId: Long, label: String) {
        val total = Store.settings.value.wakeCheckSec * 1000L
        val info = WakeCheckInfo(System.currentTimeMillis() + total, total, label)
        show(info)
        wakeLock = getSystemService(PowerManager::class.java)
            ?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "otboi:wakecheck")
            ?.also {
                it.setReferenceCounted(false)
                it.acquire(total + 60_000L)
            }
        pending.value = info
        guard.start()
        // Тихо: только вибрация. Не ответишь — дальше уже громкий будильник.
        buzz?.stop()
        buzz = Ringer(this, Sound(uri = Sound.NONE, vibrate = true, gradual = false)).also { it.start(scope) }
        try {
            startActivity(screen().addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_: Exception) {
        }
        job?.cancel()
        job = scope.launch {
            delay(total)
            if (pending.value == null) return@launch
            Store.addLog(T.wcLogMissed)
            // Сначала закрываем экран вопроса, потом звоним снова — через обычный будильник
            // (громко, с экраном звонка), чтобы экраны не наложились.
            guard.stop()
            buzz?.stop()
            buzz = null
            pending.value = null
            delay(700L)
            WakeService.start(
                this@WakeCheckService,
                WakeService.intent(this@WakeCheckService, WakeService.ACTION_RING)
                    .putExtra(WakeService.EXTRA_ALARM, alarmId)
                    .putExtra(WakeService.EXTRA_LABEL, label)
                    .putExtra(WakeService.EXTRA_REASON, T.rWakeCheck),
            )
            stop()
        }
    }

    private fun stop() {
        guard.stop()
        job?.cancel()
        job = null
        buzz?.stop()
        buzz = null
        pending.value = null
        try {
            wakeLock?.release()
        } catch (_: Exception) {
        }
        wakeLock = null
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        guard.stop()
        buzz?.stop()
        buzz = null
        pending.value = null
        scope.cancel()
        super.onDestroy()
    }
}
