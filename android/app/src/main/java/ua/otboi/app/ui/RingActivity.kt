package ua.otboi.app.ui

import android.content.Context
import android.content.Intent
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import ua.otboi.app.alarm.RingInfo
import ua.otboi.app.alarm.RingState
import ua.otboi.app.alarm.WakeService
import ua.otboi.app.data.Fmt
import ua.otboi.app.data.Store
import ua.otboi.app.data.Wear
import ua.otboi.app.i18n.T
import kotlin.math.roundToInt
import kotlin.math.sqrt
import kotlin.random.Random

/** Экран звонящего будильника — поверх блокировки. С EXTRA_PREVIEW — проба без звука из настроек. */
class RingActivity : ComponentActivity() {
    companion object {
        const val EXTRA_PREVIEW = "preview"
        const val EXTRA_TIMER = "timer"
        const val EXTRA_CHECK = "check"
        const val EXTRA_CHECK_PREVIEW = "checkPreview"
        const val EXTRA_MUSIC_PREVIEW = "musicPreview"
        /** «Вернуть экран наверх» после того, как открыли музыку: пересоздавать экран не нужно. */
        const val EXTRA_BACK = "back"

        /** Проверка музыки из окна выбора звука: открыть, нажать «play», показать, заиграла ли. */
        fun previewMusic(ctx: Context, soundUri: String) {
            ctx.startActivity(Intent(ctx, RingActivity::class.java).putExtra(EXTRA_MUSIC_PREVIEW, soundUri))
        }

        fun previewCheck(ctx: Context) {
            ctx.startActivity(Intent(ctx, RingActivity::class.java).putExtra(EXTRA_CHECK_PREVIEW, true))
        }

        fun preview(ctx: Context, style: String) {
            ctx.startActivity(Intent(ctx, RingActivity::class.java).putExtra(EXTRA_PREVIEW, style))
        }
    }

    /** Пока открыта проба, мог зазвонить настоящий будильник — показываем его. */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.getBooleanExtra(EXTRA_BACK, false)) return
        setIntent(intent)
        recreate()
    }

    /** Настоящий звонок (а не проба из настроек): за этим экраном следит RingGuard. */
    private var real = false

    override fun onStart() {
        super.onStart()
        if (real) ua.otboi.app.alarm.RingScreen.onShown(System.identityHashCode(this))
    }

    override fun onStop() {
        super.onStop()
        if (real && !isChangingConfigurations) ua.otboi.app.alarm.RingScreen.onHidden(this, System.identityHashCode(this))
    }

    /** Открыть музыку и через пару секунд вернуть этот экран поверх неё. */
    private suspend fun openMusic(link: ua.otboi.app.data.Music.Link, stillNeeded: () -> Boolean): Boolean {
        ua.otboi.app.alarm.RingScreen.musicUntil = System.currentTimeMillis() + 4_000L
        if (!ua.otboi.app.alarm.ExternalMusic.launch(this, link)) return false
        kotlinx.coroutines.delay(1_800L)
        if (stillNeeded()) {
            try {
                startActivity(
                    Intent(this, RingActivity::class.java)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
                        .putExtra(EXTRA_BACK, true)
                )
            } catch (_: Exception) {
            }
        }
        return true
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val previewStyle = intent?.getStringExtra(EXTRA_PREVIEW)
        val checkPreview = intent?.getBooleanExtra(EXTRA_CHECK_PREVIEW, false) == true
        val musicPreview = intent?.getStringExtra(EXTRA_MUSIC_PREVIEW)
        real = previewStyle == null && !checkPreview && musicPreview == null
        if (real) {
            if (Build.VERSION.SDK_INT >= 27) {
                setShowWhenLocked(true)
                setTurnScreenOn(true)
            } else {
                @Suppress("DEPRECATION")
                window.addFlags(
                    WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
                )
            }
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        ua.otboi.app.i18n.L.init(this)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.BLACK),
        )
        val timer = intent?.getBooleanExtra(EXTRA_TIMER, false) == true
        val check = intent?.getBooleanExtra(EXTRA_CHECK, false) == true
        setContent {
            OtboiTheme {
                // «Назад» звонок не прячет: иначе он играл бы, а выключить было бы негде.
                androidx.activity.compose.BackHandler(enabled = real) {}
                if (checkPreview) {
                    // Проба из настроек: тот же экран, без вибрации и без повторного звонка.
                    val total = Store.settings.value.wakeCheckSec * 1000L
                    val info = remember { ua.otboi.app.alarm.WakeCheckInfo(System.currentTimeMillis() + total, total, "") }
                    WakeCheckScreen(info, onTimeout = { finish() }) { finish() }
                } else if (check) {
                    val info by ua.otboi.app.alarm.WakeCheckService.pending.collectAsState()
                    LaunchedEffect(info) {
                        if (info == null) finish()
                    }
                    info?.let { i ->
                        WakeCheckScreen(i, onTimeout = {}) {
                            ua.otboi.app.alarm.WakeCheckService.confirm(this)
                            finish()
                        }
                    }
                } else if (timer) {
                    val total by ua.otboi.app.alarm.TimerService.ringing.collectAsState()
                    LaunchedEffect(total) {
                        if (total == null) finish()
                    }
                    total?.let { t ->
                        TimerRingScreen(
                            t,
                            onStop = {
                                ua.otboi.app.alarm.TimerService.send(this, ua.otboi.app.alarm.TimerService.ACTION_STOP)
                                finish()
                            },
                            onPlus = {
                                ua.otboi.app.alarm.TimerService.send(this, ua.otboi.app.alarm.TimerService.ACTION_PLUS)
                                finish()
                            },
                        )
                    }
                } else if (musicPreview != null) {
                    MusicCheckScreen(musicPreview, open = { link, needed -> openMusic(link, needed) }, onClose = { finish() })
                } else if (previewStyle != null) {
                    val now = System.currentTimeMillis()
                    RingScreen(
                        RingInfo(Fmt.hm(now), T.previewBanner, now),
                        Store.settings.value.snoozeMin,
                        previewStyle,
                        onDismiss = { finish() },
                        onSnooze = { finish() },
                    )
                } else {
                    val info by RingState.current.collectAsState()
                    LaunchedEffect(info) {
                        if (info == null) finish()
                    }
                    // Звук — музыка из Spotify / YouTube Music: открываем её один раз за звонок.
                    LaunchedEffect(info?.startedAt) {
                        val i = info ?: return@LaunchedEffect
                        val link = ua.otboi.app.data.Music.fromSound(i.music) ?: return@LaunchedEffect
                        if (ua.otboi.app.alarm.ExternalMusic.launchedFor == i.startedAt) return@LaunchedEffect
                        ua.otboi.app.alarm.ExternalMusic.launchedFor = i.startedAt
                        openMusic(link) { RingState.current.value?.startedAt == i.startedAt }
                    }
                    info?.let { i ->
                        RingScreen(
                            i,
                            Store.settings.value.snoozeMin,
                            Store.settings.value.dismissStyle,
                            onDismiss = {
                                WakeService.start(this, WakeService.ACTION_DISMISS)
                                finish()
                            },
                            onSnooze = {
                                WakeService.start(this, WakeService.ACTION_SNOOZE)
                                finish()
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RingScreen(info: RingInfo, snoozeMin: Int, style: String, onDismiss: () -> Unit, onSnooze: () -> Unit) {
    val accent = LocalAccent.current
    val d = LocalDigits.current
    val now by produceState(System.currentTimeMillis()) {
        while (true) {
            value = System.currentTimeMillis()
            delay(1_000L)
        }
    }
    val alarm = remember(info.alarmId) { Store.alarms.value.firstOrNull { it.id == info.alarmId } }
    // Для заданий (пример, встряхнуть) сверху места меньше — погоду не показываем.
    val compact = style == "math" || style == "shake"
    var done by remember { mutableStateOf(false) }
    val dismissOnce = {
        if (!done) {
            done = true
            onDismiss()
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(C.Bg)
            .safeDrawingPadding()
            .padding(horizontal = 24.dp, vertical = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.weight(if (compact) 0.4f else 1f))
        Txt(T.timeToGetUp, 14.sp, C.PurpleLight, FontWeight.SemiBold, letterSpacing = 3.sp)
        Spacer(Modifier.height(8.dp))
        ClockText(
            Fmt.hm(now), if (compact) d.heroSize * 0.7f else d.heroSize, d.hero, d.heroWeight, C.Hero, accent,
            spacing = d.heroSpacing,
        )
        Spacer(Modifier.height(10.dp))
        val title = if (alarm != null && alarm.label.isNotBlank()) alarm.label else T.alarmLabel(info.label)
        Txt(title, 20.sp, C.Text, FontWeight.SemiBold, align = TextAlign.Center)
        Spacer(Modifier.height(4.dp))
        Txt(info.reason, 15.sp, C.Text2, align = TextAlign.Center, lineHeight = 21.sp)

        if (alarm != null && alarm.note.isNotBlank()) {
            Spacer(Modifier.height(16.dp))
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(C.Surface2)
                    .border(1.dp, accent.copy(alpha = 0.5f), RoundedCornerShape(20.dp))
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Ic.bell, null, tint = accent, modifier = Modifier.size(26.dp))
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    SectionLabel(T.noteTitle)
                    Txt(alarm.note, 17.sp, C.Text, FontWeight.SemiBold, lineHeight = 22.sp)
                }
            }
        }

        val s by Store.settings.collectAsState()
        val w by Store.weather.collectAsState()
        val wd = w
        if (!compact && s.weather && wd != null && wd.stateId == s.stateId) {
            Spacer(Modifier.height(16.dp))
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(C.Surface)
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Ic.weather(wd.code), null, tint = accent, modifier = Modifier.size(30.dp))
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Txt(
                        "${Fmt.temp(wd.temp)} · ${T.weatherCode(wd.code)} · ${T.feels(Fmt.temp(wd.feels))}",
                        14.sp, C.Text, FontWeight.SemiBold, maxLines = 2,
                    )
                    Txt(Wear.advice(wd, Fmt.zoned(now).hour), 14.sp, C.Text2, lineHeight = 19.sp)
                }
            }
        }
        Spacer(Modifier.weight(if (compact) 0.3f else 1.3f))

        when (style) {
            "slide" -> {
                // Как на iPhone: большая кнопка «Отложить» и полоска «проведи, чтобы выключить».
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(76.dp)
                        .clip(RoundedCornerShape(38.dp))
                        .background(accent)
                        .clickable(onClick = onSnooze),
                    contentAlignment = Alignment.Center,
                ) {
                    Txt(T.snoozeBtn(snoozeMin), 19.sp, C.OnAccent, FontWeight.Bold)
                }
                Spacer(Modifier.height(28.dp))
                SlideToStop(dismissOnce)
            }
            "hold" -> {
                HoldToStop(dismissOnce)
                Spacer(Modifier.height(20.dp))
                OutlineButton(T.snoozeBtn(snoozeMin), height = 56.dp, onClick = onSnooze)
            }
            "math" -> {
                MathToStop(dismissOnce)
                Spacer(Modifier.height(12.dp))
                OutlineButton(T.snoozeBtn(snoozeMin), height = 52.dp, onClick = onSnooze)
            }
            "shake" -> {
                ShakeToStop(dismissOnce)
                Spacer(Modifier.height(20.dp))
                OutlineButton(T.snoozeBtn(snoozeMin), height = 56.dp, onClick = onSnooze)
            }
            else -> {
                PrimaryButton(T.dismiss, height = 64.dp, onClick = dismissOnce)
                Spacer(Modifier.height(12.dp))
                OutlineButton(T.snoozeBtn(snoozeMin), height = 56.dp, onClick = onSnooze)
            }
        }
    }
}

/** «Ты встал?»: обратный отсчёт по кругу и большая кнопка «Я встал». */
@Composable
private fun WakeCheckScreen(info: ua.otboi.app.alarm.WakeCheckInfo, onTimeout: () -> Unit, onOk: () -> Unit) {
    val accent = LocalAccent.current
    val track = C.Track
    val now by produceState(System.currentTimeMillis()) {
        while (true) {
            value = System.currentTimeMillis()
            delay(200L)
        }
    }
    val left = (info.deadline - now).coerceAtLeast(0L)
    LaunchedEffect(left == 0L) { if (left == 0L) onTimeout() }
    val progress = if (info.totalMs > 0) left.toFloat() / info.totalMs else 0f
    Column(
        Modifier
            .fillMaxSize()
            .background(C.Bg)
            .safeDrawingPadding()
            .padding(horizontal = 24.dp, vertical = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.weight(1f))
        Txt(T.wcTitle, 34.sp, C.Text, FontWeight.Bold, align = TextAlign.Center)
        Spacer(Modifier.height(24.dp))
        Box(Modifier.size(196.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                val sw = 10.dp.toPx()
                val inset = sw / 2
                val arc = Size(size.width - sw, size.height - sw)
                drawArc(track, 0f, 360f, false, Offset(inset, inset), arc, style = Stroke(sw))
                drawArc(accent, -90f, 360f * progress, false, Offset(inset, inset), arc, style = Stroke(sw, cap = StrokeCap.Round))
            }
            Txt("${(left + 999) / 1000}", 56.sp, C.Hero, FontWeight.Light)
        }
        Spacer(Modifier.height(20.dp))
        Txt(T.wcHint(((left + 999) / 1000).toInt()), 16.sp, C.Text2, align = TextAlign.Center, lineHeight = 22.sp)
        Spacer(Modifier.weight(1.3f))
        PrimaryButton(T.wcButton, height = 72.dp, onClick = onOk)
    }
}

/** Звонок таймера: всегда простые кнопки, без заданий. */
@Composable
private fun TimerRingScreen(total: Long, onStop: () -> Unit, onPlus: () -> Unit) {
    val accent = LocalAccent.current
    val d = LocalDigits.current
    val now by produceState(System.currentTimeMillis()) {
        while (true) {
            value = System.currentTimeMillis()
            delay(1_000L)
        }
    }
    Column(
        Modifier
            .fillMaxSize()
            .background(C.Bg)
            .safeDrawingPadding()
            .padding(horizontal = 24.dp, vertical = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.weight(1f))
        Box(
            Modifier.size(88.dp).clip(CircleShape).background(C.PurpleDeep),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Ic.hourglass, null, tint = accent, modifier = Modifier.size(44.dp))
        }
        Spacer(Modifier.height(20.dp))
        Txt(T.timerDoneTitle, 14.sp, C.PurpleLight, FontWeight.SemiBold, letterSpacing = 3.sp)
        Spacer(Modifier.height(8.dp))
        ClockText(Fmt.hm(now), d.heroSize, d.hero, d.heroWeight, C.Hero, accent, spacing = d.heroSpacing)
        Spacer(Modifier.height(10.dp))
        Txt(T.timerDone(ua.otboi.app.alarm.ClockFmt.timer(total)), 18.sp, C.Text2, align = TextAlign.Center)
        Spacer(Modifier.weight(1.3f))
        PrimaryButton(T.stop, height = 64.dp, onClick = onStop)
        Spacer(Modifier.height(12.dp))
        OutlineButton(T.plusMin(1), height = 56.dp, onClick = onPlus)
    }
}

/** Полоска «проведи, чтобы выключить»: тянешь кружок вправо до конца. */
@Composable
private fun SlideToStop(onDone: () -> Unit) {
    val accent = LocalAccent.current
    val scope = rememberCoroutineScope()
    val offset = remember { Animatable(0f) }
    BoxWithConstraints(
        Modifier
            .fillMaxWidth()
            .height(68.dp)
            .clip(RoundedCornerShape(34.dp))
            .background(C.Surface2)
            .border(1.dp, C.Stroke, RoundedCornerShape(34.dp)),
    ) {
        val density = LocalDensity.current
        val thumb = 60.dp
        val pad = 4.dp
        val maxPx = with(density) { (maxWidth - thumb - pad * 2).toPx() }.coerceAtLeast(1f)
        Txt(
            T.slideToStop, 16.sp, C.Text2, FontWeight.SemiBold,
            modifier = Modifier
                .align(Alignment.Center)
                .padding(start = thumb)
                .alpha((1f - offset.value / maxPx * 1.6f).coerceIn(0f, 1f)),
        )
        Box(
            Modifier
                .offset { IntOffset((offset.value + pad.toPx()).roundToInt(), pad.roundToPx()) }
                .size(thumb)
                .clip(CircleShape)
                .background(accent)
                .draggable(
                    orientation = Orientation.Horizontal,
                    state = rememberDraggableState { delta ->
                        scope.launch { offset.snapTo((offset.value + delta).coerceIn(0f, maxPx)) }
                    },
                    onDragStopped = {
                        if (offset.value > maxPx * 0.8f) {
                            offset.animateTo(maxPx)
                            onDone()
                        } else {
                            offset.animateTo(0f, spring())
                        }
                    },
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Ic.chevron, null, tint = C.OnAccent, modifier = Modifier.size(28.dp))
        }
    }
}

/** Круглая кнопка: держишь — заполняется кольцо, отпустил раньше — сбрасывается. */
@Composable
private fun HoldToStop(onDone: () -> Unit) {
    val accent = LocalAccent.current
    val track = C.Track
    val progress = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier
                .size(168.dp)
                .pointerInput(Unit) {
                    detectTapGestures(onPress = {
                        val job = scope.launch {
                            progress.animateTo(1f, tween(((1f - progress.value) * 1800).toInt().coerceAtLeast(1), easing = LinearEasing))
                            onDone()
                        }
                        tryAwaitRelease()
                        if (progress.value < 1f) {
                            job.cancel()
                            scope.launch { progress.animateTo(0f, tween(300)) }
                        }
                    })
                },
            contentAlignment = Alignment.Center,
        ) {
            Canvas(Modifier.fillMaxSize()) {
                val sw = 10.dp.toPx()
                val inset = sw / 2
                drawArc(track, 0f, 360f, false, Offset(inset, inset), Size(size.width - sw, size.height - sw), style = Stroke(sw))
                drawArc(
                    accent, -90f, 360f * progress.value, false, Offset(inset, inset), Size(size.width - sw, size.height - sw),
                    style = Stroke(sw, cap = StrokeCap.Round),
                )
            }
            Box(
                Modifier.size(128.dp).clip(CircleShape).background(C.Surface2),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Ic.hand, null, tint = accent, modifier = Modifier.size(44.dp))
            }
        }
        Spacer(Modifier.height(10.dp))
        Txt(T.holdToStop, 16.sp, C.Text2, FontWeight.SemiBold)
    }
}

/** Пример на сложение с цифровой клавиатурой. */
@Composable
private fun MathToStop(onDone: () -> Unit) {
    val accent = LocalAccent.current
    val d = LocalDigits.current
    var a by remember { mutableIntStateOf(Random.nextInt(12, 50)) }
    var b by remember { mutableIntStateOf(Random.nextInt(11, 50)) }
    var input by remember { mutableStateOf("") }
    var wrong by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Txt(T.mathTitle, 14.sp, C.PurpleLight, FontWeight.SemiBold)
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            ClockText("$a + $b =", 40f * d.smallScale, d.small, d.smallWeight, C.Text, C.Text)
            Spacer(Modifier.width(12.dp))
            Box(
                Modifier
                    .widthIn(min = 92.dp)
                    .height(60.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(C.Surface2)
                    .border(2.dp, if (wrong) C.Red else accent, RoundedCornerShape(16.dp))
                    .padding(horizontal = 12.dp),
                contentAlignment = Alignment.Center,
            ) {
                ClockText(input.ifEmpty { "?" }, 40f * d.smallScale, d.small, d.smallWeight, if (input.isEmpty()) C.Muted else C.Hero, accent)
            }
        }
        Spacer(Modifier.height(4.dp))
        Txt(if (wrong) T.mathWrong else " ", 13.sp, C.RedText)
        Spacer(Modifier.height(6.dp))
        val rows = listOf(listOf("1", "2", "3"), listOf("4", "5", "6"), listOf("7", "8", "9"), listOf("<", "0", "ok"))
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            rows.forEach { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { k ->
                        val isOk = k == "ok"
                        Box(
                            Modifier
                                .weight(1f)
                                .height(54.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(if (isOk) accent else C.Surface)
                                .border(1.dp, if (isOk) accent else C.StrokeDim, RoundedCornerShape(16.dp))
                                .clickable {
                                    when (k) {
                                        "<" -> input = input.dropLast(1)
                                        "ok" -> if (input.toIntOrNull() == a + b) {
                                            onDone()
                                        } else {
                                            wrong = true
                                            input = ""
                                            a = Random.nextInt(12, 50)
                                            b = Random.nextInt(11, 50)
                                        }
                                        else -> if (input.length < 3) {
                                            input += k
                                            wrong = false
                                        }
                                    }
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            when (k) {
                                "<" -> Icon(Ic.backspace, null, tint = C.Text2, modifier = Modifier.size(24.dp))
                                "ok" -> Icon(Ic.check, null, tint = C.OnAccent, modifier = Modifier.size(26.dp))
                                else -> Txt(k, 24.sp, C.Text, FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Встряхнуть телефон N раз. Если датчика нет — обычная кнопка. */
@Composable
private fun ShakeToStop(onDone: () -> Unit) {
    val ctx = LocalContext.current
    val accent = LocalAccent.current
    val track = C.Track
    val need = 15
    var count by remember { mutableIntStateOf(0) }
    val sm = remember { ctx.getSystemService(SensorManager::class.java) }
    val sensor = remember { sm?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) }
    if (sm == null || sensor == null) {
        PrimaryButton(T.dismiss, height = 64.dp, onClick = onDone)
        return
    }
    DisposableEffect(Unit) {
        var last = 0L
        val listener = object : SensorEventListener {
            override fun onSensorChanged(e: SensorEvent) {
                val (x, y, z) = Triple(e.values[0], e.values[1], e.values[2])
                val g = sqrt(x * x + y * y + z * z) / SensorManager.GRAVITY_EARTH
                val t = SystemClock.elapsedRealtime()
                if (g > 2.0f && t - last > 220) {
                    last = t
                    count++
                    if (count >= need) onDone()
                }
            }

            override fun onAccuracyChanged(s: Sensor?, accuracy: Int) {}
        }
        sm.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_GAME)
        onDispose { sm.unregisterListener(listener) }
    }
    val progress = (count.toFloat() / need).coerceIn(0f, 1f)
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(168.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                val sw = 10.dp.toPx()
                val inset = sw / 2
                drawArc(track, 0f, 360f, false, Offset(inset, inset), Size(size.width - sw, size.height - sw), style = Stroke(sw))
                drawArc(
                    accent, -90f, 360f * progress, false, Offset(inset, inset), Size(size.width - sw, size.height - sw),
                    style = Stroke(sw, cap = StrokeCap.Round),
                )
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(Ic.vibrate, null, tint = accent, modifier = Modifier.size(40.dp))
                Spacer(Modifier.height(6.dp))
                Txt(T.shakeLeft((need - count).coerceAtLeast(0)), 15.sp, C.Text, FontWeight.SemiBold)
            }
        }
        Spacer(Modifier.height(10.dp))
        Txt(T.shakeTitle, 16.sp, C.Text2, FontWeight.SemiBold, align = TextAlign.Center)
    }
}

/**
 * Проверка музыки: открываем песню в Spotify / YouTube Music, возвращаемся сюда и смотрим,
 * заиграла ли. Так же будет и утром — только там вместо этого экрана будильник.
 */
@Composable
private fun MusicCheckScreen(
    soundUri: String,
    open: suspend (ua.otboi.app.data.Music.Link, () -> Boolean) -> Boolean,
    onClose: () -> Unit,
) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val accent = LocalAccent.current
    val link = remember { ua.otboi.app.data.Music.fromSound(soundUri) }
    val name = link?.let { ua.otboi.app.data.Music.appName(it.app) } ?: ""
    // 0 — открываем, 1 — ждём звук, 2 — играет, 3 — не заиграло, 4 — нет приложения
    var stage by remember { mutableIntStateOf(0) }
    var alive by remember { mutableStateOf(true) }
    var stopped by remember { mutableStateOf(false) }
    DisposableEffect(Unit) {
        onDispose {
            alive = false
            // Экран закрыли не кнопкой (например, зазвонил настоящий будильник) — музыку тоже убираем.
            if (!stopped) ua.otboi.app.alarm.ExternalMusic.stop(ctx)
        }
    }
    LaunchedEffect(Unit) {
        if (link == null || !ua.otboi.app.alarm.ExternalMusic.installed(ctx, link.pkg)) {
            stage = 4
            return@LaunchedEffect
        }
        ua.otboi.app.alarm.ExternalMusic.raiseVolume(ctx, 0.5f)
        if (!open(link) { alive }) {
            stage = 3
            return@LaunchedEffect
        }
        stage = 1
        var pressed = false
        for (sec in 1..ua.otboi.app.data.Music.WAIT_SEC) {
            kotlinx.coroutines.delay(1_000L)
            if (ua.otboi.app.alarm.ExternalMusic.playing(ctx)) {
                stage = 2
                Store.addLog(T.lMusicOn(name))
                return@LaunchedEffect
            }
            if (sec == 6 && !pressed) {
                pressed = true
                ua.otboi.app.alarm.ExternalMusic.pressPlay(ctx)
            }
        }
        stage = 3
    }
    fun stopAndClose() {
        stopped = true
        ua.otboi.app.alarm.ExternalMusic.stop(ctx)
        onClose()
    }
    androidx.activity.compose.BackHandler { stopAndClose() }
    Column(
        Modifier.fillMaxSize().background(C.Bg).systemBarsPadding().padding(28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(Ic.music, null, tint = accent, modifier = Modifier.size(48.dp))
        Spacer(Modifier.height(16.dp))
        Txt(T.musicCheckTitle(name), 24.sp, C.Text, FontWeight.SemiBold, align = TextAlign.Center)
        Spacer(Modifier.height(12.dp))
        val (text, color) = when (stage) {
            0 -> T.musicCheckOpening(name) to C.Text2
            1 -> T.musicCheckWaiting to C.Text2
            2 -> T.musicCheckOk to C.MintText
            4 -> T.musicNotInstalled(name) to C.AmberText
            else -> T.musicCheckFail(name) to C.AmberText
        }
        Txt(text, 16.sp, color, align = TextAlign.Center, lineHeight = 22.sp, modifier = Modifier.widthIn(max = 340.dp))
        Spacer(Modifier.height(28.dp))
        PrimaryButton(if (stage == 2) T.musicCheckStop else T.done, height = 56.dp) { stopAndClose() }
    }
}
