package ua.otboi.app.alarm

import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.PowerManager
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import ua.otboi.app.ui.RingActivity

/** Виден ли сейчас экран звонка (будильник, таймер или «Ты встал?») и как на него вернуться. */
object RingScreen {
    @Volatile
    var visible = false
        private set

    /** Экран звонка спрятался только потому, что погас экран телефона: включат — он снова будет сверху. */
    @Volatile
    var parked = false
        private set

    /** До этого момента поверх нас открыта музыка (Spotify / YouTube Music) — экран вернётся сам. */
    @Volatile
    var musicUntil = 0L

    /** Экран звонка пропал с глаз: «Домой», другое приложение, выключили экран. */
    val hidden = MutableSharedFlow<Unit>(extraBufferCapacity = 4)

    /** Какой именно экран показан: старый может закрываться уже после того, как открылся новый. */
    private var owner = 0

    fun onShown(id: Int) {
        owner = id
        visible = true
        parked = false
    }

    fun onHidden(ctx: Context, id: Int) {
        if (owner != id) return
        visible = false
        parked = ctx.getSystemService(PowerManager::class.java)?.isInteractive == false
        hidden.tryEmit(Unit)
    }

    /** Звонит ли что-нибудь прямо сейчас. */
    val active: Flow<Boolean> =
        combine(RingState.current, TimerService.ringing, WakeCheckService.pending) { a, t, c ->
            a != null || t != null || c != null
        }.distinctUntilChanged()

    /** Экран того, что сейчас звонит (или null). */
    fun intent(ctx: Context): Intent? {
        val i = Intent(ctx, RingActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return when {
            RingState.current.value != null -> i
            TimerService.ringing.value != null -> i.putExtra(RingActivity.EXTRA_TIMER, true)
            WakeCheckService.pending.value != null -> i.putExtra(RingActivity.EXTRA_CHECK, true)
            else -> null
        }
    }
}

/**
 * Следит, чтобы звонок всегда можно было выключить. Если экран звонка закрыли («Домой», кнопка питания,
 * другое приложение), а звонок идёт, — показывает его снова: на заблокированном телефоне откроется
 * экран звонка, на разблокированном сверху выскочит уведомление с кнопками.
 */
class RingGuard(
    private val service: Service,
    private val scope: CoroutineScope,
    private val reshow: () -> Unit,
) {
    private var on = false
    private var watch: Job? = null
    private var job: Job? = null

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action == Intent.ACTION_SCREEN_OFF) check(1_000L, parkedOk = true)
            else check(1_500L, parkedOk = false)
        }
    }

    fun start() {
        if (on) return
        on = true
        val f = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_USER_PRESENT)
        }
        ContextCompat.registerReceiver(service, receiver, f, ContextCompat.RECEIVER_NOT_EXPORTED)
        watch = scope.launch { RingScreen.hidden.collect { check(800L, parkedOk = true) } }
    }

    fun stop() {
        if (!on) return
        on = false
        watch?.cancel()
        watch = null
        job?.cancel()
        job = null
        try {
            service.unregisterReceiver(receiver)
        } catch (_: Exception) {
        }
    }

    private fun check(ms: Long, parkedOk: Boolean) {
        job?.cancel()
        job = scope.launch {
            delay(maxOf(ms, RingScreen.musicUntil - System.currentTimeMillis()))
            if (on && !RingScreen.visible && !(parkedOk && RingScreen.parked)) reshow()
        }
    }
}
