package ua.otboi.app.alarm

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.os.SystemClock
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
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import ua.otboi.app.R
import ua.otboi.app.data.Fmt
import ua.otboi.app.data.Store
import ua.otboi.app.i18n.T
import ua.otboi.app.ui.MainActivity
import ua.otboi.app.ui.RingActivity

/** Форматы для таймера и секундомера. */
object ClockFmt {
    /** Таймер: «04:59», «1:02:03». Округляем вверх, чтобы 0:00 было ровно в момент звонка. */
    fun timer(ms: Long): String {
        val total = ((ms.coerceAtLeast(0) + 999) / 1000)
        val h = total / 3600
        val m = (total % 3600) / 60
        val s = total % 60
        return if (h > 0) "$h:${Fmt.two(m.toInt())}:${Fmt.two(s.toInt())}" else "${Fmt.two(m.toInt())}:${Fmt.two(s.toInt())}"
    }

    /** Секундомер: «00:41.27», «1:02:03.45». */
    fun stopwatch(ms: Long): String {
        val v = ms.coerceAtLeast(0)
        val h = v / 3_600_000
        val m = (v % 3_600_000) / 60_000
        val s = (v % 60_000) / 1000
        val cs = (v % 1000) / 10
        val base = if (h > 0) "$h:${Fmt.two(m.toInt())}:${Fmt.two(s.toInt())}" else "${Fmt.two(m.toInt())}:${Fmt.two(s.toInt())}"
        return "$base.${Fmt.two(cs.toInt())}"
    }
}

/**
 * Таймер. endAt — когда зазвонит (по часам телефона), remainingMs — остаток на паузе.
 * setMs — что выставлено на колёсиках (запоминается), totalMs — на сколько запущен (для кольца).
 */
data class TimerState(
    val setMs: Long = 5 * 60_000L,
    val totalMs: Long = 0L,
    val endAt: Long = 0L,
    val remainingMs: Long = 0L,
) {
    val running: Boolean get() = endAt > 0L
    val paused: Boolean get() = endAt == 0L && remainingMs > 0L
    val idle: Boolean get() = !running && !paused
    fun left(now: Long = System.currentTimeMillis()): Long = if (running) (endAt - now).coerceAtLeast(0L) else remainingMs
}

/** Секундомер: startedAt — elapsedRealtime запуска (0 — стоит), laps — время от старта на каждом круге. */
data class StopwatchState(
    val startedAt: Long = 0L,
    val accumulated: Long = 0L,
    val laps: List<Long> = emptyList(),
) {
    val running: Boolean get() = startedAt > 0L
    fun elapsed(now: Long = SystemClock.elapsedRealtime()): Long = accumulated + if (running) (now - startedAt).coerceAtLeast(0L) else 0L

    /** Длительности кругов (по порядку). */
    val lapDurations: List<Long>
        get() = laps.mapIndexed { i, t -> t - (if (i == 0) 0L else laps[i - 1]) }
}

object Clocks {
    const val ACTION_TIMER_END = "ua.otboi.app.timer.END"
    const val ACTION_TIMER_PAUSE = "ua.otboi.app.timer.PAUSE"
    const val ACTION_TIMER_RESUME = "ua.otboi.app.timer.RESUME"
    const val ACTION_TIMER_RESET = "ua.otboi.app.timer.RESET"
    const val ACTION_TIMER_PLUS = "ua.otboi.app.timer.PLUS"
    const val ACTION_SW_PAUSE = "ua.otboi.app.stopwatch.PAUSE"
    const val ACTION_SW_RESUME = "ua.otboi.app.stopwatch.RESUME"
    const val ACTION_SW_RESET = "ua.otboi.app.stopwatch.RESET"
    const val CH_TIMER = "timer"
    const val EXTRA_TAB = "tab"
    const val TAB_TIMER = 4

    private const val ID_TIMER = 7_001
    private const val ID_STOPWATCH = 7_002
    private const val RC_TIMER = 60

    private lateinit var prefs: SharedPreferences
    private val _timer = MutableStateFlow(TimerState())
    val timer: StateFlow<TimerState> = _timer.asStateFlow()
    private val _sw = MutableStateFlow(StopwatchState())
    val stopwatch: StateFlow<StopwatchState> = _sw.asStateFlow()

    @Synchronized
    fun init(ctx: Context) {
        if (::prefs.isInitialized) return
        prefs = ctx.applicationContext.getSharedPreferences("otboi_clocks", Context.MODE_PRIVATE)
        _timer.value = runCatching {
            val o = JSONObject(prefs.getString("timer", null) ?: "{}")
            TimerState(o.optLong("set", 5 * 60_000L), o.optLong("total"), o.optLong("end"), o.optLong("left"))
        }.getOrDefault(TimerState())
        _sw.value = runCatching {
            val o = JSONObject(prefs.getString("stopwatch", null) ?: "{}")
            val laps = o.optJSONArray("laps")?.let { a -> List(a.length()) { a.getLong(it) } } ?: emptyList()
            var st = StopwatchState(o.optLong("start"), o.optLong("acc"), laps)
            // После перезагрузки elapsedRealtime начинается заново — останавливаем на том, что было.
            if (st.startedAt > SystemClock.elapsedRealtime()) st = st.copy(startedAt = 0L)
            st
        }.getOrDefault(StopwatchState())
    }

    /** После запуска процесса (в т. ч. после перезагрузки): вернуть будильник таймера и уведомления. */
    fun restore(ctx: Context) {
        init(ctx)
        val t = _timer.value
        if (t.running) {
            if (t.endAt <= System.currentTimeMillis()) {
                onTimerEnd(ctx)
            } else {
                scheduleTimer(ctx, t.endAt)
                timerNotification(ctx)
            }
        } else if (t.paused) {
            timerNotification(ctx)
        }
        if (_sw.value.running || _sw.value.elapsed() > 0) swNotification(ctx)
    }

    private fun saveTimer(t: TimerState) {
        _timer.value = t
        if (::prefs.isInitialized) {
            prefs.edit().putString(
                "timer",
                JSONObject().put("set", t.setMs).put("total", t.totalMs).put("end", t.endAt).put("left", t.remainingMs).toString(),
            ).apply()
        }
    }

    private fun saveSw(s: StopwatchState) {
        _sw.value = s
        if (::prefs.isInitialized) {
            prefs.edit().putString(
                "stopwatch",
                JSONObject().put("start", s.startedAt).put("acc", s.accumulated).put("laps", JSONArray(s.laps)).toString(),
            ).apply()
        }
    }

    // MARK: таймер

    /** Запустить на ms. remember — запомнить как выставленное на колёсиках. */
    fun startTimer(ctx: Context, ms: Long, remember: Boolean = true) {
        if (ms <= 0L) return
        val now = System.currentTimeMillis()
        val t = _timer.value
        saveTimer(TimerState(setMs = if (remember) ms else t.setMs, totalMs = ms, endAt = now + ms))
        scheduleTimer(ctx, now + ms)
        timerNotification(ctx)
    }

    fun pauseTimer(ctx: Context) {
        val t = _timer.value
        if (!t.running) return
        saveTimer(t.copy(endAt = 0L, remainingMs = t.left().coerceAtLeast(1L)))
        cancelTimerAlarm(ctx)
        timerNotification(ctx)
    }

    fun resumeTimer(ctx: Context) {
        val t = _timer.value
        if (!t.paused) return
        val end = System.currentTimeMillis() + t.remainingMs
        saveTimer(t.copy(endAt = end, remainingMs = 0L))
        scheduleTimer(ctx, end)
        timerNotification(ctx)
    }

    fun resetTimer(ctx: Context) {
        saveTimer(TimerState(setMs = _timer.value.setMs))
        cancelTimerAlarm(ctx)
        cancel(ctx, ID_TIMER)
    }

    /** +N минут: к идущему, к паузе, а если таймер стоит — запустить на N минут. */
    fun addToTimer(ctx: Context, ms: Long) {
        val t = _timer.value
        when {
            t.running -> {
                val end = t.endAt + ms
                saveTimer(t.copy(endAt = end, totalMs = t.totalMs + ms))
                scheduleTimer(ctx, end)
                timerNotification(ctx)
            }
            t.paused -> {
                saveTimer(t.copy(remainingMs = t.remainingMs + ms, totalMs = t.totalMs + ms))
                timerNotification(ctx)
            }
            else -> startTimer(ctx, ms, remember = false)
        }
    }

    fun setTimerValue(ms: Long) {
        val t = _timer.value
        if (t.idle) saveTimer(t.copy(setMs = ms))
    }

    /** Время вышло: сбрасываем таймер и звоним. */
    fun onTimerEnd(ctx: Context) {
        val t = _timer.value
        if (!t.running) return
        val total = t.totalMs
        saveTimer(TimerState(setMs = t.setMs))
        cancel(ctx, ID_TIMER)
        TimerService.ring(ctx, total)
    }

    private fun timerIntent(ctx: Context, action: String, code: Int): PendingIntent = PendingIntent.getBroadcast(
        ctx, code, Intent(ctx, ClockReceiver::class.java).setAction(action),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private fun scheduleTimer(ctx: Context, at: Long) {
        val am = ctx.getSystemService(AlarmManager::class.java) ?: return
        val op = timerIntent(ctx, ACTION_TIMER_END, RC_TIMER)
        try {
            if (Build.VERSION.SDK_INT >= 31 && !am.canScheduleExactAlarms()) {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, op)
            } else {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, op)
            }
        } catch (_: SecurityException) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, op)
        }
    }

    private fun cancelTimerAlarm(ctx: Context) {
        ctx.getSystemService(AlarmManager::class.java)?.cancel(timerIntent(ctx, ACTION_TIMER_END, RC_TIMER))
    }

    // MARK: секундомер

    fun swStart(ctx: Context) {
        val s = _sw.value
        if (s.running) return
        saveSw(s.copy(startedAt = SystemClock.elapsedRealtime()))
        swNotification(ctx)
    }

    fun swPause(ctx: Context) {
        val s = _sw.value
        if (!s.running) return
        saveSw(s.copy(accumulated = s.elapsed(), startedAt = 0L))
        swNotification(ctx)
    }

    fun swReset(ctx: Context) {
        saveSw(StopwatchState())
        cancel(ctx, ID_STOPWATCH)
    }

    fun swLap() {
        val s = _sw.value
        if (!s.running || s.laps.size >= 99) return
        saveSw(s.copy(laps = s.laps + s.elapsed()))
    }

    // MARK: уведомления в шторке

    fun createChannel(ctx: Context) {
        val nm = ctx.getSystemService(NotificationManager::class.java) ?: return
        val ch = android.app.NotificationChannel(CH_TIMER, T.chTimer, NotificationManager.IMPORTANCE_LOW).apply {
            description = T.chTimerDesc
            setShowBadge(false)
        }
        nm.createNotificationChannel(ch)
    }

    private fun accent(): Int = ua.otboi.app.ui.Palettes.byId(Store.settings.value.themeId).accent.toInt()

    fun openTimerTab(ctx: Context): PendingIntent = PendingIntent.getActivity(
        ctx, 110,
        Intent(ctx, MainActivity::class.java).putExtra(EXTRA_TAB, TAB_TIMER)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private fun post(ctx: Context, id: Int, n: Notification) {
        try {
            ctx.getSystemService(NotificationManager::class.java)?.notify(id, n)
        } catch (_: SecurityException) {
        }
    }

    private fun cancel(ctx: Context, id: Int) {
        ctx.getSystemService(NotificationManager::class.java)?.cancel(id)
    }

    private fun base(ctx: Context): NotificationCompat.Builder = NotificationCompat.Builder(ctx, CH_TIMER)
        .setSmallIcon(R.drawable.ic_notif)
        .setColor(accent())
        .setOngoing(true)
        .setOnlyAlertOnce(true)
        .setSilent(true)
        .setCategory(NotificationCompat.CATEGORY_STOPWATCH)
        .setContentIntent(openTimerTab(ctx))

    private fun timerNotification(ctx: Context) {
        val t = _timer.value
        val b = base(ctx)
        if (t.running) {
            b.setContentTitle(T.timerNotifTitle)
                .setContentText(T.timerEndsAt(Fmt.hm(t.endAt)))
                .setUsesChronometer(true)
                .setChronometerCountDown(true)
                .setWhen(t.endAt)
                .setShowWhen(true)
                .addAction(0, T.plusMin(1), timerIntent(ctx, ACTION_TIMER_PLUS, 61))
                .addAction(0, T.cPause, timerIntent(ctx, ACTION_TIMER_PAUSE, 62))
                .addAction(0, T.cReset, timerIntent(ctx, ACTION_TIMER_RESET, 63))
        } else if (t.paused) {
            b.setContentTitle(T.timerPausedTitle)
                .setContentText(T.timerLeft(ClockFmt.timer(t.remainingMs)))
                .setShowWhen(false)
                .addAction(0, T.cResume, timerIntent(ctx, ACTION_TIMER_RESUME, 64))
                .addAction(0, T.cReset, timerIntent(ctx, ACTION_TIMER_RESET, 63))
        } else {
            cancel(ctx, ID_TIMER)
            return
        }
        post(ctx, ID_TIMER, b.build())
    }

    private fun swNotification(ctx: Context) {
        val s = _sw.value
        val b = base(ctx).setContentTitle(T.swNotifTitle)
        if (s.running) {
            b.setUsesChronometer(true)
                .setWhen(System.currentTimeMillis() - s.elapsed())
                .setShowWhen(true)
                .addAction(0, T.cPause, timerIntent(ctx, ACTION_SW_PAUSE, 65))
        } else if (s.elapsed() > 0) {
            b.setContentText(T.swPaused(ClockFmt.stopwatch(s.elapsed())))
                .setShowWhen(false)
                .addAction(0, T.cResume, timerIntent(ctx, ACTION_SW_RESUME, 66))
                .addAction(0, T.cReset, timerIntent(ctx, ACTION_SW_RESET, 67))
        } else {
            cancel(ctx, ID_STOPWATCH)
            return
        }
        post(ctx, ID_STOPWATCH, b.build())
    }
}

/** Кнопки в уведомлениях таймера/секундомера и сам звонок таймера. */
class ClockReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        Clocks.init(context)
        when (intent.action) {
            Clocks.ACTION_TIMER_END -> Clocks.onTimerEnd(context)
            Clocks.ACTION_TIMER_PAUSE -> Clocks.pauseTimer(context)
            Clocks.ACTION_TIMER_RESUME -> Clocks.resumeTimer(context)
            Clocks.ACTION_TIMER_RESET -> Clocks.resetTimer(context)
            Clocks.ACTION_TIMER_PLUS -> Clocks.addToTimer(context, 60_000L)
            Clocks.ACTION_SW_PAUSE -> Clocks.swPause(context)
            Clocks.ACTION_SW_RESUME -> Clocks.swStart(context)
            Clocks.ACTION_SW_RESET -> Clocks.swReset(context)
            WakeCheck.ACTION_DUE -> WakeCheckService.show(
                context,
                intent.getLongExtra(WakeCheck.EXTRA_ALARM, Scheduler.TEST_ID),
                intent.getStringExtra(WakeCheck.EXTRA_LABEL) ?: Fmt.hm(System.currentTimeMillis()),
            )
        }
    }
}

/**
 * Звонок таймера: своя маленькая служба, чтобы не мешать будильнику (он может ждать отбоя).
 * Звонит до 10 минут, потом замолкает сам.
 */
class TimerService : Service() {
    companion object {
        const val ACTION_RING = "ua.otboi.app.timer.RING"
        const val ACTION_STOP = "ua.otboi.app.timer.STOP"
        const val ACTION_PLUS = "ua.otboi.app.timer.PLUS1"
        const val ACTION_SHOW = "ua.otboi.app.timer.SHOW"
        const val EXTRA_TOTAL = "total"
        private const val ID = 7_003
        private const val ID_AGAIN = 7_004

        /** На сколько был таймер, который сейчас звонит (null — не звонит). */
        val ringing = MutableStateFlow<Long?>(null)

        fun ring(ctx: Context, totalMs: Long) {
            try {
                ContextCompat.startForegroundService(
                    ctx, Intent(ctx, TimerService::class.java).setAction(ACTION_RING).putExtra(EXTRA_TOTAL, totalMs),
                )
            } catch (e: Exception) {
                Store.addLog(T.lStartFail(e.javaClass.simpleName))
            }
        }

        fun send(ctx: Context, action: String) {
            try {
                ctx.startService(Intent(ctx, TimerService::class.java).setAction(action))
            } catch (_: Exception) {
                ringing.value = null
            }
        }

        fun pending(ctx: Context, action: String, code: Int): PendingIntent = PendingIntent.getService(
            ctx, code, Intent(ctx, TimerService::class.java).setAction(action),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var ringer: Ringer? = null
    private var autoStop: Job? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var fgId = ID
    private val guard = RingGuard(this, scope) { reshow() }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_RING -> start(intent.getLongExtra(EXTRA_TOTAL, 0L))
            ACTION_SHOW -> if (ringing.value != null) reshow() else stopSelf()
            ACTION_PLUS -> {
                stopRinging()
                Clocks.init(this)
                Clocks.startTimer(this, 60_000L, remember = false)
            }
            else -> stopRinging()
        }
        return START_NOT_STICKY
    }

    /** Экран звонка закрыли или уведомление смахнули, а таймер звонит — показываем снова. */
    private fun reshow() {
        val total = ringing.value ?: return
        val old = fgId
        fgId = if (old == ID) ID_AGAIN else ID
        show(total)
        getSystemService(NotificationManager::class.java)?.cancel(old)
    }

    private fun show(total: Long) {
        val full = PendingIntent.getActivity(
            this, 120,
            Intent(this, RingActivity::class.java).putExtra(RingActivity.EXTRA_TIMER, true)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_USER_ACTION),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val n = NotificationCompat.Builder(this, Notifs.CH_RING)
            .setSmallIcon(R.drawable.ic_notif)
            .setColor(ua.otboi.app.ui.Palettes.byId(Store.settings.value.themeId).accent.toInt())
            .setContentTitle(T.timerDoneTitle)
            .setContentText(T.timerDone(ClockFmt.timer(total)))
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setFullScreenIntent(full, true)
            .setContentIntent(full)
            .setDeleteIntent(pending(this, ACTION_SHOW, 123))
            .addAction(0, T.stop, pending(this, ACTION_STOP, 121))
            .addAction(0, T.plusMin(1), pending(this, ACTION_PLUS, 122))
            .build()
        val type = if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0
        try {
            ServiceCompat.startForeground(this, fgId, n, type)
        } catch (e: Exception) {
            Store.addLog(T.lServiceError(e.javaClass.simpleName))
        }
    }

    private fun start(total: Long) {
        show(total)
        val pm = getSystemService(PowerManager::class.java)
        wakeLock = pm?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "otboi:timer")?.also {
            it.setReferenceCounted(false)
            it.acquire(11 * 60_000L)
        }
        ringer?.stop()
        ringer = Ringer(this, Store.settings.value.timerSound).also { it.start(scope) }
        ringing.value = total
        guard.start()
        // Если приложение на экране — сразу показываем экран звонка.
        try {
            startActivity(
                Intent(this, RingActivity::class.java).putExtra(RingActivity.EXTRA_TIMER, true)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        } catch (_: Exception) {
        }
        autoStop?.cancel()
        autoStop = scope.launch {
            delay(10 * 60_000L)
            stopRinging()
        }
    }

    private fun stopRinging() {
        guard.stop()
        autoStop?.cancel()
        autoStop = null
        ringer?.stop()
        ringer = null
        ringing.value = null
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
        ringer?.stop()
        ringer = null
        ringing.value = null
        scope.cancel()
        super.onDestroy()
    }
}
