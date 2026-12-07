package ua.otboi.app.ui

import android.app.Activity
import android.content.Intent
import android.media.RingtoneManager
import android.net.Uri
import android.provider.OpenableColumns
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import ua.otboi.app.alarm.ClockFmt
import ua.otboi.app.alarm.Clocks
import ua.otboi.app.data.Fmt
import ua.otboi.app.data.Store
import ua.otboi.app.i18n.T

/** Вкладка «Таймер»: таймер и секундомер. */
@Composable
fun ClocksScreen() {
    var stopwatch by rememberSaveable { mutableStateOf(false) }
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .padding(top = 12.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Segmented(listOf(T.segTimer, T.segStopwatch), if (stopwatch) 1 else 0) { stopwatch = it == 1 }
        if (stopwatch) StopwatchPane() else TimerPane()
    }
}

@Composable
private fun Segmented(items: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    val accent = LocalAccent.current
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(C.Surface)
            .border(1.dp, C.StrokeDim, RoundedCornerShape(24.dp))
            .padding(4.dp),
    ) {
        items.forEachIndexed { i, label ->
            val sel = i == selected
            Box(
                Modifier
                    .weight(1f)
                    .height(40.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(if (sel) accent else C.Surface)
                    .clickable { onSelect(i) },
                contentAlignment = Alignment.Center,
            ) {
                Txt(label, 15.sp, if (sel) C.OnAccent else C.Text2, FontWeight.SemiBold)
            }
        }
    }
}

/** Текущее время, пока что-то идёт: часто для секундомера, раз в 200 мс для таймера. */
@Composable
private fun ticking(active: Boolean, everyMs: Long, clock: () -> Long): Long {
    val state = produceState(clock(), active) {
        value = clock()
        while (active) {
            delay(everyMs)
            value = clock()
        }
    }
    return state.value
}

// MARK: таймер

@Composable
private fun TimerPane() {
    val ctx = LocalContext.current
    val t by Clocks.timer.collectAsState()
    val now = ticking(t.running, 200L) { System.currentTimeMillis() }
    if (t.idle) TimerSetup(t.setMs) else TimerRunning(t, now)
    TimerSoundRow()
    // Чтобы колёсики не потеряли выставленное при повороте экрана и т. п.
    LaunchedEffect(Unit) { Clocks.init(ctx) }
}

@Composable
private fun TimerSetup(setMs: Long) {
    val ctx = LocalContext.current
    val d = LocalDigits.current
    val accent = LocalAccent.current
    val total = setMs / 1000
    var h by remember { mutableIntStateOf((total / 3600).toInt().coerceIn(0, 23)) }
    var m by remember { mutableIntStateOf(((total % 3600) / 60).toInt()) }
    var s by remember { mutableIntStateOf((total % 60).toInt()) }
    val ms = (h * 3600L + m * 60L + s) * 1000L
    LaunchedEffect(ms) { Clocks.setTimerValue(ms) }

    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
        listOf(Triple(24, h, T.unitH), Triple(60, m, T.unitM), Triple(60, s, T.unitS)).forEachIndexed { i, (count, v, unit) ->
            if (i > 0) {
                androidx.compose.material3.Text(
                    ":", color = accent, fontFamily = d.small, fontWeight = d.smallWeight,
                    fontSize = (40f * d.smallScale).fixedSp(), modifier = Modifier.padding(horizontal = 2.dp).padding(bottom = 20.dp),
                )
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Wheel(count, v, width = 92.dp) { nv ->
                    when (i) {
                        0 -> h = nv
                        1 -> m = nv
                        else -> s = nv
                    }
                }
                Txt(unit, 12.sp, C.Text3)
            }
        }
    }
    PrimaryButton(T.cStart, enabled = ms > 0) { Clocks.startTimer(ctx, ms) }

    SectionLabel(T.quickStart, Modifier.padding(top = 4.dp))
    val presets = listOf(1, 3, 5, 10, 15, 30, 60)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        presets.chunked(4).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { min ->
                    Box(
                        Modifier
                            .weight(1f)
                            .height(46.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(C.Surface)
                            .border(1.dp, C.StrokeDim, RoundedCornerShape(16.dp))
                            .clickable { Clocks.startTimer(ctx, min * 60_000L, remember = false) },
                        contentAlignment = Alignment.Center,
                    ) {
                        Txt(if (min >= 60) T.hours(min / 60) else T.minutes(min), 14.sp, C.Text, FontWeight.SemiBold)
                    }
                }
                repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun TimerRunning(t: ua.otboi.app.alarm.TimerState, now: Long) {
    val ctx = LocalContext.current
    val d = LocalDigits.current
    val accent = LocalAccent.current
    val track = C.Track
    val left = t.left(now)
    val progress = if (t.totalMs > 0) (left.toFloat() / t.totalMs).coerceIn(0f, 1f) else 0f

    Box(Modifier.fillMaxWidth().padding(top = 8.dp), contentAlignment = Alignment.Center) {
        Box(Modifier.size(272.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                val sw = 12.dp.toPx()
                val inset = sw / 2
                val arcSize = Size(size.width - sw, size.height - sw)
                drawArc(track, 0f, 360f, false, Offset(inset, inset), arcSize, style = Stroke(sw))
                drawArc(
                    if (t.paused) accent.copy(alpha = 0.45f) else accent, -90f, 360f * progress, false,
                    Offset(inset, inset), arcSize, style = Stroke(sw, cap = StrokeCap.Round),
                )
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                val text = ClockFmt.timer(left)
                ClockText(text, (if (text.length > 5) 50f else 64f) * d.smallScale, d.small, d.smallWeight, C.Hero, accent)
                Txt(T.timerOf(ClockFmt.timer(t.totalMs)), 14.sp, C.Text3)
            }
        }
    }
    Txt(
        if (t.paused) T.timerPausedLabel else T.timerEndsAt(Fmt.hm(t.endAt)),
        15.sp, if (t.paused) C.AmberText else C.Text2, FontWeight.SemiBold,
        align = TextAlign.Center, modifier = Modifier.fillMaxWidth(),
    )
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlineButton(T.cReset, height = 56.dp, modifier = Modifier.weight(1f)) { Clocks.resetTimer(ctx) }
        if (t.paused) {
            PrimaryButton(T.cResume, height = 56.dp, modifier = Modifier.weight(1f)) { Clocks.resumeTimer(ctx) }
        } else {
            PrimaryButton(T.cPause, height = 56.dp, modifier = Modifier.weight(1f)) { Clocks.pauseTimer(ctx) }
        }
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        listOf(1, 5).forEach { n ->
            Box(
                Modifier
                    .weight(1f)
                    .height(44.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(C.PurpleDeep)
                    .clickable { Clocks.addToTimer(ctx, n * 60_000L) },
                contentAlignment = Alignment.Center,
            ) {
                Txt(T.plusMin(n), 14.sp, C.PurplePale, FontWeight.SemiBold)
            }
        }
    }
}

/** Мелодия таймера: то же окно выбора, что у будильника. */
@Composable
private fun TimerSoundRow() {
    val ctx = LocalContext.current
    val accent = LocalAccent.current
    val s by Store.settings.collectAsState()
    val sound = s.timerSound
    var open by remember { mutableStateOf(false) }
    fun set(v: ua.otboi.app.data.Sound) = Store.updateSettings { it.copy(timerSound = v.copy(gradual = false)) }

    val pickRingtone = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        if (res.resultCode != Activity.RESULT_OK) return@rememberLauncherForActivityResult
        @Suppress("DEPRECATION")
        val uri: Uri? = res.data?.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
        when {
            uri == null -> {}
            uri == Settings.System.DEFAULT_ALARM_ALERT_URI -> set(sound.copy(uri = "", name = "", file = false))
            else -> set(
                sound.copy(
                    uri = uri.toString(), file = false,
                    name = runCatching { RingtoneManager.getRingtone(ctx, uri)?.getTitle(ctx) }.getOrNull() ?: "",
                )
            )
        }
    }
    val pickFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        runCatching { ctx.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
        val name = runCatching {
            ctx.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        }.getOrNull()?.substringBeforeLast('.') ?: ""
        set(sound.copy(uri = uri.toString(), name = name, file = true))
    }

    CardBox(onClick = { open = true }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(if (sound.vibrationOnly) Ic.vibrate else Ic.music, null, tint = accent, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Txt(T.timerSoundLabel, 12.sp, C.Text3)
                Txt(sound.displayName, 15.sp, C.Text, FontWeight.SemiBold, maxLines = 1)
            }
            Icon(Ic.chevron, null, tint = C.Text3, modifier = Modifier.size(18.dp))
        }
    }
    if (open) {
        SoundPicker(
            current = sound,
            onPick = { set(it) },
            onPhone = {
                val i = Intent(RingtoneManager.ACTION_RINGTONE_PICKER)
                    .putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_ALARM)
                    .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
                    .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false)
                    .putExtra(RingtoneManager.EXTRA_RINGTONE_DEFAULT_URI, Settings.System.DEFAULT_ALARM_ALERT_URI)
                    .putExtra(RingtoneManager.EXTRA_RINGTONE_TITLE, T.soundPickTitle)
                runCatching { pickRingtone.launch(i) }
            },
            onFile = { runCatching { pickFile.launch(arrayOf("audio/*")) } },
            onClose = { open = false },
        )
    }
}

// MARK: секундомер

@Composable
private fun StopwatchPane() {
    val ctx = LocalContext.current
    val d = LocalDigits.current
    val accent = LocalAccent.current
    val sw by Clocks.stopwatch.collectAsState()
    val now = ticking(sw.running, 33L) { android.os.SystemClock.elapsedRealtime() }
    val elapsed = sw.elapsed(now)

    Box(
        Modifier
            .fillMaxWidth()
            .padding(top = 8.dp)
            .clip(RoundedCornerShape(28.dp))
            .background(C.Surface)
            .border(1.dp, C.StrokeDim, RoundedCornerShape(28.dp))
            .padding(vertical = 34.dp),
        contentAlignment = Alignment.Center,
    ) {
        val text = ClockFmt.stopwatch(elapsed)
        ClockText(text, (if (text.length > 8) 46f else 60f) * d.smallScale, d.small, d.smallWeight, C.Hero, accent)
    }

    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        when {
            sw.running -> {
                OutlineButton(T.cLap, height = 56.dp, modifier = Modifier.weight(1f)) { Clocks.swLap() }
                PrimaryButton(T.cPause, height = 56.dp, modifier = Modifier.weight(1f)) { Clocks.swPause(ctx) }
            }
            elapsed > 0 -> {
                OutlineButton(T.cReset, height = 56.dp, modifier = Modifier.weight(1f)) { Clocks.swReset(ctx) }
                PrimaryButton(T.cResume, height = 56.dp, modifier = Modifier.weight(1f)) { Clocks.swStart(ctx) }
            }
            else -> PrimaryButton(T.cStart, height = 56.dp, modifier = Modifier.weight(1f)) { Clocks.swStart(ctx) }
        }
    }

    // Круги: сверху текущий, лучший — зелёным, худший — красным (когда кругов хотя бы два).
    val laps = sw.lapDurations
    if (laps.isNotEmpty() || (sw.running && elapsed > 0)) {
        val best = if (laps.size >= 2) laps.min() else -1L
        val worst = if (laps.size >= 2) laps.max() else -1L
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(22.dp))
                .background(C.Surface)
                .border(1.dp, C.StrokeDim, RoundedCornerShape(22.dp))
                .padding(horizontal = 16.dp, vertical = 6.dp),
        ) {
            val current = elapsed - (sw.laps.lastOrNull() ?: 0L)
            LapRow(T.lapN(laps.size + 1), ClockFmt.stopwatch(current), ClockFmt.stopwatch(elapsed), C.Text)
            laps.indices.reversed().forEach { i ->
                Box(Modifier.fillMaxWidth().height(1.dp).background(C.StrokeDim))
                val color = when (laps[i]) {
                    best -> C.MintText
                    worst -> C.RedText
                    else -> C.Text2
                }
                LapRow(T.lapN(i + 1), ClockFmt.stopwatch(laps[i]), ClockFmt.stopwatch(sw.laps[i]), color)
            }
        }
    }
}

@Composable
private fun LapRow(title: String, lap: String, total: String, color: androidx.compose.ui.graphics.Color) {
    Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Txt(title, 14.sp, color, FontWeight.SemiBold, modifier = Modifier.weight(1f))
        Txt(lap, 15.sp, color, FontWeight.SemiBold)
        Spacer(Modifier.width(16.dp))
        Txt(total, 13.sp, C.Text3, modifier = Modifier.widthIn(min = 78.dp), align = TextAlign.End)
    }
}
