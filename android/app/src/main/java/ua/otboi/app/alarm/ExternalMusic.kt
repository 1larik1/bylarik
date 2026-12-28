package ua.otboi.app.alarm

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.net.Uri
import android.view.KeyEvent
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import ua.otboi.app.OtboiApp
import ua.otboi.app.data.Music
import kotlin.math.roundToInt

/**
 * Управление музыкой в Spotify / YouTube Music во время будильника:
 * открыть песню, нажать «play», поднять громкость мультимедиа и потом всё вернуть.
 */
object ExternalMusic {
    /** Для какого звонка (RingInfo.startedAt) музыку уже открыли — чтобы не открывать дважды. */
    @Volatile
    var launchedFor = 0L

    @Volatile
    private var restoreVolume = -1

    /** Когда открыли музыку: она может заиграть с опозданием, уже после «Выключить». */
    @Volatile
    private var launchedAt = 0L
    private var late: Job? = null

    fun installed(ctx: Context, pkg: String): Boolean = try {
        ctx.packageManager.getPackageInfo(pkg, 0)
        true
    } catch (_: Exception) {
        false
    }

    /**
     * Открыть музыку. Только с видимого экрана: из фона Android не даёт открывать другие приложения.
     * Сначала адрес «сразу играть», если приложение его не поймёт — обычная ссылка.
     */
    fun launch(activity: Activity, link: Music.Link): Boolean {
        late?.cancel()
        launchedAt = System.currentTimeMillis()
        val referrer = Uri.parse("android-app://" + activity.packageName)
        for (uri in listOf(link.playUri, link.url).distinct()) {
            val i = Intent(Intent.ACTION_VIEW, Uri.parse(uri))
                .setPackage(link.pkg)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                .putExtra(Intent.EXTRA_REFERRER, referrer)
            try {
                activity.startActivity(i)
                return true
            } catch (_: Exception) {
            }
        }
        return false
    }

    /** Играет ли сейчас музыка (любое приложение на громкости мультимедиа). */
    fun playing(ctx: Context): Boolean = try {
        ctx.getSystemService(AudioManager::class.java)?.isMusicActive == true
    } catch (_: Exception) {
        false
    }

    private fun key(ctx: Context, code: Int) {
        val am = ctx.getSystemService(AudioManager::class.java) ?: return
        try {
            am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, code))
            am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, code))
        } catch (_: Exception) {
        }
    }

    fun pressPlay(ctx: Context) = key(ctx, KeyEvent.KEYCODE_MEDIA_PLAY)

    fun pause(ctx: Context) = key(ctx, KeyEvent.KEYCODE_MEDIA_PAUSE)

    /** Желаемая громкость музыки: как у будильника, но не тише 60 %. */
    fun target(ctx: Context): Float {
        val am = ctx.getSystemService(AudioManager::class.java) ?: return 0.7f
        val max = am.getStreamMaxVolume(AudioManager.STREAM_ALARM)
        val ratio = if (max > 0) am.getStreamVolume(AudioManager.STREAM_ALARM).toFloat() / max else 0.7f
        return ratio.coerceIn(0.6f, 1f)
    }

    /** Поднять громкость мультимедиа до доли от максимума (только вверх). Старую запоминаем. */
    fun raiseVolume(ctx: Context, fraction: Float) {
        val am = ctx.getSystemService(AudioManager::class.java) ?: return
        try {
            val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
            if (max <= 0) return
            val cur = am.getStreamVolume(AudioManager.STREAM_MUSIC)
            if (restoreVolume < 0) restoreVolume = cur
            val want = (max * fraction.coerceIn(0.05f, 1f)).roundToInt().coerceIn(1, max)
            if (cur < want) am.setStreamVolume(AudioManager.STREAM_MUSIC, want, 0)
        } catch (_: Exception) {
        }
    }

    fun restoreVolume(ctx: Context) {
        val v = restoreVolume
        restoreVolume = -1
        if (v < 0) return
        try {
            ctx.getSystemService(AudioManager::class.java)?.setStreamVolume(AudioManager.STREAM_MUSIC, v, 0)
        } catch (_: Exception) {
        }
    }

    /** Будильник выключили или отложили: пауза и прежняя громкость. */
    fun stop(ctx: Context) {
        if (playing(ctx)) {
            pause(ctx)
        } else if (System.currentTimeMillis() - launchedAt < 40_000L) {
            // Музыку открыли, но она ещё не заиграла: если заиграет сейчас — сразу ставим на паузу.
            val app = ctx.applicationContext
            late?.cancel()
            late = OtboiApp.scope.launch {
                repeat(15) {
                    delay(1_000L)
                    if (playing(app)) {
                        pause(app)
                        return@launch
                    }
                }
            }
        }
        restoreVolume(ctx)
        launchedFor = 0L
        launchedAt = 0L
    }
}
