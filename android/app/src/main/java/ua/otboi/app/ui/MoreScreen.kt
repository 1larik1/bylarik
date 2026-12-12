package ua.otboi.app.ui

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import ua.otboi.app.alarm.Scheduler
import ua.otboi.app.alarm.WakeCheck
import ua.otboi.app.alarm.WakeService
import ua.otboi.app.data.Feed
import ua.otboi.app.data.Fmt
import ua.otboi.app.data.DismissStyles
import ua.otboi.app.data.Store
import ua.otboi.app.i18n.T
import ua.otboi.app.net.BackupApi
import ua.otboi.app.net.Telegram
import ua.otboi.app.update.Updater
import ua.otboi.app.alarm.Voice
import ua.otboi.app.alarm.VoiceText
import ua.otboi.app.widget.Widgets

/** Разделы «Ещё»: у каждого свой экран. */
private object Pages {
    const val READY = "ready"
    const val THEMES = "themes"
    const val DIGITS = "digits"
    const val WIDGET = "widget"
    const val DISMISS = "dismiss"
    const val VOICE = "voice"
    const val WAKECHECK = "wakecheck"
    const val ALERT = "alert"
    const val WEATHER = "weather"
    const val CHANNELS = "channels"
    const val TEST = "test"
    const val VERSION = "version"
    const val LOG = "log"
}

@Composable
fun MoreScreen() {
    var page by rememberSaveable { mutableStateOf("") }
    BackHandler(enabled = page.isNotEmpty()) { page = "" }
    AnimatedContent(
        targetState = page,
        transitionSpec = {
            if (targetState.isNotEmpty()) {
                (slideInHorizontally { it / 3 } + fadeIn()) togetherWith (slideOutHorizontally { -it / 6 } + fadeOut())
            } else {
                (slideInHorizontally { -it / 6 } + fadeIn()) togetherWith (slideOutHorizontally { it / 3 } + fadeOut())
            }
        },
        label = "more",
    ) { p ->
        if (p.isEmpty()) MoreMenu { page = it } else MorePage(p) { page = "" }
    }
}

@Composable
private fun MoreMenu(open: (String) -> Unit) {
    val ctx = LocalContext.current
    val s by Store.settings.collectAsState()
    val log by Store.log.collectAsState()
    val update by Updater.state.collectAsState()
    val tick = rememberResumeTick()
    var confirmDelete by remember { mutableStateOf(false) }
    val missing = remember(tick) { Perms.items(ctx).count { !it.ok } }
    val version = remember {
        runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName }.getOrNull() ?: ""
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .padding(top = 12.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Txt(T.moreTitle, 26.sp, C.Text, FontWeight.Bold)
        Spacer(Modifier.height(4.dp))
        MenuRow(
            Ic.shield, T.menuReady,
            if (missing == 0) T.readyOk else T.readyMissing(missing),
            subtitleColor = if (missing == 0) C.MintText else C.RedText,
            alert = missing > 0,
        ) { open(Pages.READY) }

        SectionLabel(T.grpLook, Modifier.padding(top = 12.dp, start = 4.dp))
        MenuRow(Ic.palette, T.menuThemes, T.themeName(s.themeId)) { open(Pages.THEMES) }
        MenuRow(Ic.digits, T.menuDigits, T.digitName(s.digitStyle)) { open(Pages.DIGITS) }
        MenuRow(Ic.widget, T.menuWidget, T.shapeName(s.widgetShape)) { open(Pages.WIDGET) }

        SectionLabel(T.grpAlarm, Modifier.padding(top = 12.dp, start = 4.dp))
        MenuRow(Ic.hand, T.menuDismiss, T.dismissName(s.dismissStyle) + " · " + T.snoozeBtn(s.snoozeMin).lowercase(T.locale)) {
            open(Pages.DISMISS)
        }
        MenuRow(Ic.speaker, T.menuVoice, if (s.voice) T.voiceOn else T.voiceOff) { open(Pages.VOICE) }
        MenuRow(
            Ic.shield, T.menuWakeCheck,
            if (s.wakeCheck) T.voiceOn + " · " + T.minutes(s.wakeCheckMin) else T.voiceOff,
        ) { open(Pages.WAKECHECK) }
        MenuRow(
            Ic.warn, T.menuAlert,
            T.alertSummary(if (s.delayAfterClearMin == 0) T.immediately else T.afterMin(s.delayAfterClearMin), s.maxWaitHours),
        ) { open(Pages.ALERT) }
        MenuRow(Ic.weather(2), T.menuWeather, if (s.weather) T.on else T.off) { open(Pages.WEATHER) }
        MenuRow(Ic.plane, T.menuChannels, s.channels.joinToString(", ") { "@$it" }.ifEmpty { "—" }) { open(Pages.CHANNELS) }

        SectionLabel(T.grpOther, Modifier.padding(top = 12.dp, start = 4.dp))
        MenuRow(Ic.flask, T.menuTest, T.testButton) { open(Pages.TEST) }
        val info = Updater.infoOf(update)
        MenuRow(
            Ic.refresh, T.menuVersion,
            if (info != null) T.updateAvailable(info.versionName) else "bylarik $version",
            subtitleColor = if (info != null) C.PurpleLight else C.Text3,
            alert = info != null,
        ) { open(Pages.VERSION) }
        MenuRow(Ic.list, T.menuLog, T.logCount(log.size)) { open(Pages.LOG) }

        Spacer(Modifier.height(10.dp))
        OutlineButton(T.deleteApp, color = C.RedText, height = 48.dp) { confirmDelete = true }
        Txt(T.deleteAppHint, 12.sp, C.Text3, modifier = Modifier.align(Alignment.CenterHorizontally))
        Spacer(Modifier.height(8.dp))
        Txt(T.footer(version), 12.sp, C.Muted, lineHeight = 16.sp)
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            containerColor = C.Sheet,
            title = { Txt(T.deleteConfirmTitle, 18.sp, C.Text, FontWeight.SemiBold) },
            text = { Txt(T.deleteConfirmText, 14.sp, C.Text2, lineHeight = 19.sp) },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    Scheduler.cancelAll(ctx)
                    runCatching { ctx.stopService(Intent(ctx, WakeService::class.java)) }
                    runCatching {
                        ctx.startActivity(
                            Intent(Intent.ACTION_DELETE, Uri.parse("package:" + ctx.packageName))
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        )
                    }
                }) { Txt(T.delete, 15.sp, C.RedText, FontWeight.SemiBold) }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) { Txt(T.cancel, 15.sp, C.Text2, FontWeight.SemiBold) }
            },
        )
    }
}

/** Строка меню: иконка, название, текущее значение, стрелка. */
@Composable
private fun MenuRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    subtitleColor: Color = C.Text3,
    alert: Boolean = false,
    onClick: () -> Unit,
) {
    val accent = LocalAccent.current
    val shape = RoundedCornerShape(20.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .clip(shape)
            .background(C.Surface)
            .border(1.dp, if (alert) accent.copy(alpha = 0.6f) else C.StrokeDim, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(38.dp).clip(RoundedCornerShape(12.dp)).background(C.PurpleDeep),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, null, tint = C.PurplePale, modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Txt(title, 15.sp, C.Text, FontWeight.SemiBold, maxLines = 1)
            Txt(subtitle, 12.sp, subtitleColor, maxLines = 1)
        }
        if (alert) {
            Box(Modifier.size(8.dp).clip(CircleShape).background(accent))
            Spacer(Modifier.width(8.dp))
        }
        Icon(Ic.chevron, null, tint = C.Text3, modifier = Modifier.size(18.dp))
    }
}

/** Экран одного раздела: «‹ Назад» и заголовок, ниже — только этот раздел. */
@Composable
private fun MorePage(id: String, onBack: () -> Unit) {
    val title = when (id) {
        Pages.READY -> T.menuReady
        Pages.THEMES -> T.menuThemes
        Pages.DIGITS -> T.menuDigits
        Pages.WIDGET -> T.menuWidget
        Pages.DISMISS -> T.menuDismiss
        Pages.VOICE -> T.menuVoice
        Pages.WAKECHECK -> T.menuWakeCheck
        Pages.ALERT -> T.menuAlert
        Pages.WEATHER -> T.menuWeather
        Pages.CHANNELS -> T.menuChannels
        Pages.TEST -> T.menuTest
        Pages.VERSION -> T.menuVersion
        else -> T.menuLog
    }
    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().padding(start = 8.dp, end = 20.dp, top = 6.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier.size(48.dp).clip(CircleShape).clickable(onClick = onBack),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Ic.back, T.back, tint = C.Text, modifier = Modifier.size(24.dp))
            }
            Spacer(Modifier.width(4.dp))
            Txt(title, 22.sp, C.Text, FontWeight.Bold, maxLines = 1)
        }
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(top = 8.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            when (id) {
                Pages.READY -> ReadyPage()
                Pages.THEMES -> ThemesPage()
                Pages.DIGITS -> DigitsPage()
                Pages.WIDGET -> WidgetPage()
                Pages.DISMISS -> DismissPage()
                Pages.VOICE -> VoicePage()
                Pages.WAKECHECK -> WakeCheckPage()
                Pages.ALERT -> AlertPage()
                Pages.WEATHER -> WeatherPage()
                Pages.CHANNELS -> ChannelsPage()
                Pages.TEST -> TestPage()
                Pages.VERSION -> VersionSection()
                else -> LogPage()
            }
        }
    }
}

@Composable
private fun ReadyPage() {
    val ctx = LocalContext.current
    val accent = LocalAccent.current
    val tick = rememberResumeTick()
    var refresh by remember { mutableIntStateOf(0) }
    val perms = remember(tick, refresh) { Perms.items(ctx) }
    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        refresh++
        if (!granted) Perms.open(ctx, "notif")
    }
    val missing = perms.filter { !it.ok }
    if (missing.isEmpty()) {
        CardBox(background = C.MintBg, border = C.MintBg) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(28.dp).clip(CircleShape).background(C.Mint), contentAlignment = Alignment.Center) {
                    Icon(Ic.check, T.done, tint = C.MintBg, modifier = Modifier.size(16.dp))
                }
                Spacer(Modifier.width(12.dp))
                Txt(T.allSet, 14.sp, C.MintText, FontWeight.SemiBold)
            }
        }
    } else {
        missing.forEach { p ->
            CardBox(
                onClick = {
                    if (p.key == "notif" && Build.VERSION.SDK_INT >= 33) {
                        notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    } else {
                        Perms.open(ctx, p.key)
                    }
                },
                border = C.Stroke,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Txt(p.title, 15.sp, C.Text, FontWeight.SemiBold)
                        Txt(p.hint, 12.sp, C.Text3, lineHeight = 16.sp)
                    }
                    Spacer(Modifier.width(10.dp))
                    Box(Modifier.clip(RoundedCornerShape(16.dp)).background(accent).padding(horizontal = 12.dp, vertical = 7.dp)) {
                        Txt(T.allow, 13.sp, C.OnAccent, FontWeight.SemiBold)
                    }
                }
            }
        }
    }
    Txt(T.vendorHint, 12.sp, C.Text3, lineHeight = 16.sp)
    OutlineButton(T.openAppSettings, height = 46.dp) { Perms.open(ctx, "app") }
}

@Composable
private fun ThemesPage() {
    val s by Store.settings.collectAsState()
    Palettes.all.chunked(2).forEach { row ->
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            row.forEach { p -> ThemeCard(p, p.id == s.themeId, Modifier.weight(1f)) { Store.updateSettings { it.copy(themeId = p.id) } } }
            if (row.size == 1) Spacer(Modifier.weight(1f))
        }
    }
}

@Composable
private fun DigitsPage() {
    val s by Store.settings.collectAsState()
    val accent = LocalAccent.current
    DigitStyle.entries.forEach { style ->
        val sel = style.id == s.digitStyle
        val shape = RoundedCornerShape(22.dp)
        Row(
            Modifier
                .fillMaxWidth()
                .clip(shape)
                .background(C.Surface)
                .border(if (sel) 2.dp else 1.dp, if (sel) accent else C.Stroke, shape)
                .clickable { Store.updateSettings { it.copy(digitStyle = style.id) } }
                .padding(horizontal = 18.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ClockText("07:30", 54f * style.smallScale, style.small, style.smallWeight, C.Hero, accent)
            Spacer(Modifier.width(16.dp))
            Txt(T.digitName(style.id), 15.sp, if (sel) C.Text else C.Text2, FontWeight.SemiBold, modifier = Modifier.weight(1f))
            if (sel) Icon(Ic.check, null, tint = accent, modifier = Modifier.size(20.dp))
        }
    }
}

@Composable
private fun WidgetPage() {
    val ctx = LocalContext.current
    val s by Store.settings.collectAsState()
    val tick = rememberResumeTick()
    Txt(T.widgetHint, 13.sp, C.Text2, lineHeight = 18.sp)
    Txt(T.widgetShapeLabel, 14.sp, C.Text2)
    val current = Widgets.styleOf(s.widgetShape)
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Widgets.styles.chunked(2).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { shape ->
                    WidgetShapeCard(shape, current == shape, Modifier.weight(1f)) {
                        Store.updateSettings { it.copy(widgetShape = shape) }
                    }
                }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
    T.widgetStyleHint(current)?.let { Txt(it, 12.sp, C.Text3, lineHeight = 16.sp) }
    val hasWidget = remember(tick) { Widgets.hasAny(ctx) }
    val canPin = remember { Widgets.canPin(ctx) }
    when {
        hasWidget -> Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Ic.check, null, tint = C.Mint, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Txt(T.widgetAdded, 14.sp, C.MintText, FontWeight.SemiBold)
        }
        canPin -> OutlineButton(T.widgetAdd, height = 48.dp) {
            if (!Widgets.requestPin(ctx)) Toast.makeText(ctx, T.widgetManual, Toast.LENGTH_LONG).show()
        }
        else -> Txt(T.widgetManual, 12.sp, C.Text3, lineHeight = 16.sp)
    }
}

/** Карточка формы виджета с маленьким рисунком. */
@Composable
private fun WidgetShapeCard(shape: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val accent = LocalAccent.current
    val d = LocalDigits.current
    val cardShape = RoundedCornerShape(20.dp)
    Column(
        modifier
            .clip(cardShape)
            .background(C.Surface)
            .border(if (selected) 2.dp else 1.dp, if (selected) accent else C.Stroke, cardShape)
            .clickable(onClick = onClick)
            .padding(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.fillMaxWidth().height(96.dp), contentAlignment = Alignment.Center) {
            if (shape == "big") {
                // Без фона: цифры прямо на «обоях».
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(84.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(androidx.compose.ui.graphics.Brush.linearGradient(listOf(C.PurpleDeep, C.Surface2))),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        ClockText("07:30", 34f * d.smallScale, d.small, d.smallWeight, C.Text, C.Text)
                        Box(Modifier.size(56.dp, 4.dp).clip(RoundedCornerShape(2.dp)).background(C.Text2))
                    }
                }
            } else if (shape == "line") {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(40.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(C.Sheet)
                        .border(1.dp, C.Stroke, RoundedCornerShape(14.dp))
                        .padding(horizontal = 10.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        ClockText("07:30", 18f * d.smallScale, d.small, d.smallWeight, C.Hero, accent)
                        Spacer(Modifier.width(6.dp))
                        Box(Modifier.size(18.dp, 8.dp).clip(RoundedCornerShape(4.dp)).background(C.MintBg))
                        Spacer(Modifier.weight(1f))
                        Box(Modifier.size(22.dp, 5.dp).clip(RoundedCornerShape(3.dp)).background(C.Muted))
                    }
                }
            } else if (shape == "alarm") {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(76.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(C.Sheet)
                        .border(1.dp, C.Stroke, RoundedCornerShape(16.dp))
                        .padding(10.dp),
                ) {
                    Row(Modifier.align(Alignment.TopStart), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Ic.bell, null, tint = accent, modifier = Modifier.size(11.dp))
                        Spacer(Modifier.width(4.dp))
                        Box(Modifier.size(30.dp, 4.dp).clip(RoundedCornerShape(2.dp)).background(C.Muted))
                    }
                    ClockText("07:30", 24f * d.smallScale, d.small, d.smallWeight, C.Hero, accent, modifier = Modifier.align(Alignment.CenterStart))
                    Box(Modifier.align(Alignment.BottomStart).size(44.dp, 4.dp).clip(RoundedCornerShape(2.dp)).background(C.Muted))
                }
            } else if (shape == "round") {
                Box(
                    Modifier.size(92.dp).clip(CircleShape).background(C.Sheet).border(2.dp, accent, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(Modifier.size(6.dp).clip(CircleShape).background(C.Mint))
                        ClockText("07:30", 24f * d.smallScale, d.small, d.smallWeight, C.Hero, accent)
                        Box(Modifier.size(34.dp, 4.dp).clip(RoundedCornerShape(2.dp)).background(C.Muted))
                    }
                }
            } else {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(76.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(C.Sheet)
                        .border(1.dp, C.Stroke, RoundedCornerShape(16.dp))
                        .padding(10.dp),
                ) {
                    ClockText("07:30", 26f * d.smallScale, d.small, d.smallWeight, C.Hero, accent, modifier = Modifier.align(Alignment.TopStart))
                    Box(Modifier.align(Alignment.TopEnd).size(26.dp, 10.dp).clip(RoundedCornerShape(5.dp)).background(C.MintBg))
                    Box(Modifier.align(Alignment.BottomStart).size(48.dp, 5.dp).clip(RoundedCornerShape(3.dp)).background(C.Muted))
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Txt(T.shapeName(shape), 13.sp, if (selected) C.Text else C.Text2, FontWeight.SemiBold)
            if (selected) {
                Spacer(Modifier.width(6.dp))
                Icon(Ic.check, null, tint = accent, modifier = Modifier.size(16.dp))
            }
        }
    }
}

@Composable
private fun DismissPage() {
    val ctx = LocalContext.current
    val s by Store.settings.collectAsState()
    val accent = LocalAccent.current
    DismissStyles.all.forEach { id ->
        val sel = id == s.dismissStyle
        val shape = RoundedCornerShape(20.dp)
        Row(
            Modifier
                .fillMaxWidth()
                .clip(shape)
                .background(if (sel) C.Surface2 else C.Surface)
                .border(if (sel) 2.dp else 1.dp, if (sel) accent else C.StrokeDim, shape)
                .clickable { Store.updateSettings { it.copy(dismissStyle = id) } }
                .padding(start = 14.dp, end = 10.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            DismissMini(id)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Txt(T.dismissName(id), 15.sp, C.Text, FontWeight.SemiBold)
                Txt(T.dismissDesc(id), 12.sp, C.Text3, lineHeight = 16.sp)
            }
            Spacer(Modifier.width(8.dp))
            Box(
                Modifier
                    .clip(RoundedCornerShape(16.dp))
                    .background(C.PurpleDeep)
                    .clickable { RingActivity.preview(ctx, id) }
                    .padding(horizontal = 10.dp, vertical = 7.dp),
            ) {
                Txt(T.dismissTry, 12.sp, C.PurplePale, FontWeight.SemiBold)
            }
        }
    }
    Txt(T.dismissNotifHint, 12.sp, C.Text3, lineHeight = 16.sp)
    Txt(T.snoozeFor, 14.sp, C.Text2, modifier = Modifier.padding(top = 6.dp))
    ChipRow(listOf(5, 10, 15, 20, 30), s.snoozeMin, { T.minutes(it) }) { v ->
        Store.updateSettings { it.copy(snoozeMin = v) }
    }
}

/** Крошечный рисунок способа выключения. */
@Composable
private fun DismissMini(id: String) {
    val accent = LocalAccent.current
    Box(
        Modifier.size(46.dp, 64.dp).clip(RoundedCornerShape(10.dp)).background(C.Bg).border(1.dp, C.Stroke, RoundedCornerShape(10.dp)).padding(5.dp),
        contentAlignment = Alignment.BottomCenter,
    ) {
        when (id) {
            "slide" -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.fillMaxWidth().height(9.dp).clip(RoundedCornerShape(5.dp)).background(accent))
                Spacer(Modifier.height(5.dp))
                Box(Modifier.fillMaxWidth().height(9.dp).clip(RoundedCornerShape(5.dp)).background(C.Surface2)) {
                    Box(Modifier.size(9.dp).clip(CircleShape).background(accent))
                }
            }
            "hold" -> Box(Modifier.padding(bottom = 3.dp).size(24.dp).clip(CircleShape).border(3.dp, accent, CircleShape))
            "math" -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                repeat(3) {
                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        repeat(3) { Box(Modifier.size(9.dp, 6.dp).clip(RoundedCornerShape(2.dp)).background(C.Surface2)) }
                    }
                    Spacer(Modifier.height(2.dp))
                }
            }
            "shake" -> Icon(Ic.vibrate, null, tint = accent, modifier = Modifier.padding(bottom = 6.dp).size(22.dp))
            else -> Column {
                Box(Modifier.fillMaxWidth().height(9.dp).clip(RoundedCornerShape(5.dp)).background(accent))
                Spacer(Modifier.height(4.dp))
                Box(Modifier.fillMaxWidth().height(9.dp).clip(RoundedCornerShape(5.dp)).border(1.dp, C.Chip, RoundedCornerShape(5.dp)))
            }
        }
    }
}

@Composable
private fun VoicePage() {
    val ctx = LocalContext.current
    val s by Store.settings.collectAsState()
    val alarms by Store.alarms.collectAsState()
    val scope = rememberCoroutineScope()
    val voice = remember { Voice(ctx) }
    DisposableEffect(Unit) { onDispose { voice.shutdown() } }
    var lang by remember { mutableStateOf<ua.otboi.app.i18n.Strings?>(null) }
    var support by remember { mutableStateOf<Voice.Support?>(null) }
    LaunchedEffect(Unit) {
        lang = voice.language()
        support = voice.support()
    }
    var speaking by remember { mutableStateOf(false) }
    // Пример — для ближайшего будильника (с его описанием и напоминанием).
    val next = remember(alarms) { Scheduler.next(alarms, java.time.ZonedDateTime.now())?.first }
    val sample = VoiceText.build(lang ?: T, s, next, null)

    ToggleRow(T.voiceToggle, T.voiceToggleHint, s.voice) { v -> Store.updateSettings { it.copy(voice = v) } }
    if (s.voice) {
        ToggleRow(T.voiceWeatherT, null, s.voiceWeather) { v -> Store.updateSettings { it.copy(voiceWeather = v) } }
        ToggleRow(T.voiceAlertT, null, s.voiceAlert) { v -> Store.updateSettings { it.copy(voiceAlert = v) } }
        ToggleRow(T.voiceNoteT, null, s.voiceNote) { v -> Store.updateSettings { it.copy(voiceNote = v) } }
        ToggleRow(T.voiceRepeatT, T.voiceRepeatHint, s.voiceRepeat) { v -> Store.updateSettings { it.copy(voiceRepeat = v) } }
    }
    SectionLabel(T.voiceSample, Modifier.padding(top = 6.dp))
    CardBox {
        Row(verticalAlignment = Alignment.Top) {
            Icon(Ic.speaker, null, tint = LocalAccent.current, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(12.dp))
            Txt(sample, 15.sp, C.Text, lineHeight = 21.sp, modifier = Modifier.weight(1f))
        }
    }
    PrimaryButton(if (speaking) T.stop else T.voiceListen, height = 50.dp, enabled = support != Voice.Support.NONE) {
        if (speaking) {
            voice.stop()
            speaking = false
        } else {
            scope.launch {
                speaking = true
                val l = voice.language()
                if (l != null) voice.say(VoiceText.build(l, Store.settings.value, next, null), l, alarm = false)
                speaking = false
            }
        }
    }
    if (support == Voice.Support.ENGLISH_ONLY || support == Voice.Support.NONE) {
        Txt(
            if (support == Voice.Support.NONE) T.voiceNoEngine else T.voiceEnglishOnly,
            13.sp, C.AmberText, lineHeight = 18.sp,
        )
        OutlineButton(T.voiceTtsSettings, height = 46.dp) {
            runCatching {
                ctx.startActivity(Intent("com.android.settings.TTS_SETTINGS").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }.onFailure {
                runCatching { ctx.startActivity(Intent(android.provider.Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            }
        }
    }
    Txt(T.voiceVibrationHint, 12.sp, C.Text3, lineHeight = 16.sp)
}

@Composable
private fun AlertPage() {
    val s by Store.settings.collectAsState()
    Txt(T.whenAfterClear, 14.sp, C.Text2)
    ChipRow(listOf(0, 5, 10, 15, 30), s.delayAfterClearMin, { if (it == 0) T.immediately else T.afterMin(it) }) { v ->
        Store.updateSettings { it.copy(delayAfterClearMin = v) }
    }
    Txt(T.maxWait, 14.sp, C.Text2)
    ChipRow(listOf(1, 2, 3, 4, 6, 8), s.maxWaitHours, { T.hours(it) }) { v ->
        Store.updateSettings { it.copy(maxWaitHours = v) }
    }
    Txt(T.maxWaitHint, 12.sp, C.Text3, lineHeight = 16.sp)
    if (s.districtId > 0) {
        ToggleRow(T.neighborsTitle, T.neighborsHint, s.neighborsCount) { v -> Store.updateSettings { it.copy(neighborsCount = v) } }
    }
    ToggleRow(T.economyTitle, if (s.economy) T.economyOn else T.economyOff, s.economy) { v ->
        Store.updateSettings { it.copy(economy = v) }
    }
    Txt(T.sourcesHint(BackupApi.NAME), 12.sp, C.Text3, lineHeight = 16.sp)
}

@Composable
private fun WeatherPage() {
    val s by Store.settings.collectAsState()
    ToggleRow(T.weatherToggle, T.weatherToggleHint, s.weather) { v -> Store.updateSettings { it.copy(weather = v) } }
}

@Composable
private fun ChannelsPage() {
    val s by Store.settings.collectAsState()
    val scope = rememberCoroutineScope()
    ChannelsEditor(s.channels) { scope.launch { Feed.refresh() } }
}

@Composable
private fun TestPage() {
    val ctx = LocalContext.current
    PrimaryButton(T.testButton) {
        val at = Scheduler.scheduleTest(ctx)
        Store.addLog(T.lTest(Fmt.hm(at)))
        Toast.makeText(ctx, T.testToast(Fmt.hm(at)), Toast.LENGTH_LONG).show()
    }
    Txt(T.testHint, 12.sp, C.Text3, lineHeight = 16.sp)
}

@Composable
private fun LogPage() {
    val log by Store.log.collectAsState()
    if (log.isEmpty()) Txt(T.logEmpty, 13.sp, C.Text3)
    log.forEach { e ->
        Row {
            Txt(Fmt.dateTime(e.time), 12.sp, C.Text3, modifier = Modifier.width(92.dp))
            Txt(e.text, 13.sp, C.Text2, lineHeight = 17.sp, modifier = Modifier.weight(1f))
        }
    }
}

/** Карточка темы с маленьким превью. */
@Composable
private fun ThemeCard(p: Palette, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(18.dp)
    val accent = Color(p.accent)
    Column(
        modifier
            .clip(shape)
            .background(C.Surface)
            .border(if (selected) 2.dp else 1.dp, if (selected) LocalAccent.current else C.Stroke, shape)
            .clickable(onClick = onClick)
            .padding(10.dp),
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(58.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(Color(p.bg))
                .border(1.dp, Color(p.stroke), RoundedCornerShape(12.dp))
                .padding(horizontal = 10.dp, vertical = 8.dp),
        ) {
            Txt("07:30", 20.sp, Color(p.hero), FontWeight.SemiBold, modifier = Modifier.align(Alignment.TopStart))
            Box(
                Modifier
                    .align(Alignment.BottomStart)
                    .size(46.dp, 6.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(Color(p.track))
            ) { Box(Modifier.fillMaxHeight().width(28.dp).background(accent)) }
            Box(Modifier.align(Alignment.BottomEnd).size(18.dp).clip(CircleShape).background(accent))
        }
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Txt(T.themeName(p.id), 13.sp, if (selected) C.Text else C.Text2, FontWeight.SemiBold, modifier = Modifier.weight(1f))
            if (selected) Icon(Ic.check, null, tint = LocalAccent.current, modifier = Modifier.size(16.dp))
        }
    }
}

@Composable
private fun ChannelsEditor(channels: List<String>, onChanged: () -> Unit) {
    var input by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }
    channels.forEach { ch ->
        CardBox(padding = PaddingValues(start = 16.dp, end = 8.dp, top = 6.dp, bottom = 6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Txt("@$ch", 15.sp, C.Text, FontWeight.Medium, modifier = Modifier.weight(1f))
                Box(
                    Modifier.size(40.dp).clip(CircleShape).clickable {
                        Store.updateSettings { it.copy(channels = it.channels - ch) }
                        onChanged()
                    },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Ic.trash, T.deleteChannel(ch), tint = C.Text3, modifier = Modifier.size(20.dp))
                }
            }
        }
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        InputField(input, {
            input = it
            error = ""
        }, T.channelPlaceholder, Modifier.weight(1f))
        Spacer(Modifier.width(8.dp))
        val accent = LocalAccent.current
        Box(
            Modifier
                .height(48.dp)
                .clip(RoundedCornerShape(24.dp))
                .background(accent)
                .clickable {
                    val clean = Telegram.cleanChannel(input)
                    error = when {
                        Telegram.isPrivateLink(input) -> T.errPrivate
                        clean.length < 4 -> T.errNotChannel
                        channels.any { it.equals(clean, ignoreCase = true) } -> T.errExists
                        else -> ""
                    }
                    if (error.isEmpty()) {
                        Store.updateSettings { it.copy(channels = it.channels + clean) }
                        input = ""
                        onChanged()
                    }
                }
                .padding(horizontal = 18.dp),
            contentAlignment = Alignment.Center,
        ) {
            Txt(T.add, 14.sp, C.OnAccent, FontWeight.SemiBold)
        }
    }
    if (error.isNotEmpty()) Txt(error, 12.sp, C.RedText)
    Txt(T.channelsHint, 12.sp, C.Text3, lineHeight = 16.sp)
}

@Composable
private fun WakeCheckPage() {
    val ctx = LocalContext.current
    val s by Store.settings.collectAsState()
    ToggleRow(T.wcToggle, T.wcToggleHint, s.wakeCheck) { v ->
        Store.updateSettings { it.copy(wakeCheck = v) }
        if (!v) WakeCheck.cancel(ctx)
    }
    if (s.wakeCheck) {
        SectionLabel(T.wcAfter, Modifier.padding(top = 6.dp))
        ChipRow(listOf(1, 2, 3, 5, 10), s.wakeCheckMin, { T.minutes(it) }) { v ->
            Store.updateSettings { it.copy(wakeCheckMin = v) }
        }
        SectionLabel(T.wcWait, Modifier.padding(top = 6.dp))
        ChipRow(listOf(30, 60, 120), s.wakeCheckSec, { if (it < 60) T.wcSec(it) else T.minutes(it / 60) }) { v ->
            Store.updateSettings { it.copy(wakeCheckSec = v) }
        }
    }
    CardBox {
        Row(verticalAlignment = Alignment.Top) {
            Icon(Ic.shield, null, tint = LocalAccent.current, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(12.dp))
            Txt(T.wcExplain, 14.sp, C.Text2, lineHeight = 20.sp, modifier = Modifier.weight(1f))
        }
    }
    OutlineButton(T.dismissTry, height = 50.dp) { RingActivity.previewCheck(ctx) }
}
