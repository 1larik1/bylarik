package ua.otboi.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.delay
import android.content.ClipboardManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import ua.otboi.app.alarm.ExternalMusic
import ua.otboi.app.alarm.Preview
import ua.otboi.app.data.Music
import ua.otboi.app.net.Http
import ua.otboi.app.data.Sound
import ua.otboi.app.i18n.T

/**
 * Окно выбора мелодии: встроенные мелодии bylarik (с прослушиванием), мелодии телефона,
 * свой файл, только вибрация.
 */
@Composable
fun SoundPicker(
    current: Sound,
    onPick: (Sound) -> Unit,
    onPhone: () -> Unit,
    onFile: () -> Unit,
    onClose: () -> Unit,
    /** Показывать раздел «Музыка» (Spotify / YouTube Music) — только для будильников. */
    allowMusic: Boolean = false,
) {
    val ctx = LocalContext.current
    var playing by remember { mutableStateOf<String?>(null) }
    var musicApp by remember { mutableStateOf<String?>(null) }
    DisposableEffect(Unit) { onDispose { Preview.stop() } }
    // Свернули приложение или выключили экран — прослушивание замолкает.
    androidx.lifecycle.compose.LifecycleEventEffect(androidx.lifecycle.Lifecycle.Event.ON_STOP) {
        Preview.stop()
        playing = null
    }
    LaunchedEffect(playing) {
        if (playing != null) {
            delay(15_000L)
            Preview.stop()
            playing = null
        }
    }
    fun toggle(uri: String) {
        if (playing == uri) {
            Preview.stop()
            playing = null
        } else {
            playing = if (Preview.play(ctx, uri)) uri else null
        }
    }
    val maxH = (LocalConfiguration.current.screenHeightDp * 0.85f).dp

    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp), contentAlignment = Alignment.Center) {
            CardBox(
                modifier = Modifier.heightIn(max = maxH),
                background = C.Sheet,
                border = C.Stroke,
                radius = 28.dp,
                padding = PaddingValues(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 14.dp),
            ) {
                Txt(T.soundPickerTitle, 20.sp, C.Text, FontWeight.SemiBold, modifier = Modifier.padding(start = 4.dp))
                Spacer(Modifier.height(12.dp))
                Column(
                    Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    SectionLabel(T.soundBuiltIn, Modifier.padding(start = 4.dp))
                    Sound.melodies.forEach { id ->
                        val uri = Sound.BUILTIN + id
                        PickRow(
                            title = T.melodyName(id),
                            icon = Ic.music,
                            selected = current.uri == uri,
                            playing = playing == uri,
                            onPlay = { toggle(uri) },
                        ) {
                            onPick(current.copy(uri = uri, name = "", file = false))
                            if (playing != uri) toggle(uri)
                        }
                    }
                    if (allowMusic) {
                        Spacer(Modifier.height(4.dp))
                        SectionLabel(T.musicSection, Modifier.padding(start = 4.dp))
                        val cur = current.music
                        listOf(Music.SPOTIFY, Music.YTM).forEach { app ->
                            val sel = cur?.app == app
                            PickRow(
                                title = Music.appName(app),
                                subtitle = if (sel) current.displayName.takeIf { it != Music.appName(app) } ?: T.musicKind(cur!!.kind) else T.musicPickHint,
                                icon = Ic.music,
                                selected = sel,
                                playing = false,
                                onPlay = null,
                            ) {
                                Preview.stop()
                                playing = null
                                musicApp = app
                            }
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    SectionLabel(T.soundOther, Modifier.padding(start = 4.dp))
                    val phone = !current.vibrationOnly && !current.file && current.builtin == null && current.music == null
                    PickRow(
                        title = T.soundFromPhone,
                        subtitle = if (phone) current.displayName else null,
                        icon = Ic.music,
                        selected = phone,
                        playing = phone && playing == current.uri,
                        onPlay = if (phone) ({ toggle(current.uri) }) else null,
                    ) {
                        Preview.stop()
                        playing = null
                        onPhone()
                    }
                    PickRow(
                        title = T.soundFromFile,
                        subtitle = if (current.file) current.displayName else null,
                        icon = Ic.folder,
                        selected = current.file && !current.vibrationOnly,
                        playing = current.file && playing == current.uri,
                        onPlay = if (current.file) ({ toggle(current.uri) }) else null,
                    ) {
                        Preview.stop()
                        playing = null
                        onFile()
                    }
                    PickRow(
                        title = T.soundVibrationOnly,
                        icon = Ic.vibrate,
                        selected = current.vibrationOnly,
                        playing = false,
                        onPlay = null,
                    ) {
                        Preview.stop()
                        playing = null
                        onPick(current.copy(uri = Sound.NONE, name = "", vibrate = true, file = false))
                    }
                }
                Spacer(Modifier.height(12.dp))
                PrimaryButton(T.done, height = 50.dp) {
                    Preview.stop()
                    onClose()
                }
            }
        }
    }
    musicApp?.let { app ->
        MusicLinkDialog(
            app = app,
            current = current.music?.takeIf { it.app == app },
            currentName = current.name,
            onSave = { link, title ->
                onPick(current.copy(uri = link.soundUri, name = title, file = false))
                musicApp = null
            },
            onClose = { musicApp = null },
        )
    }
}

/** Окно «Музыка из Spotify / YouTube Music»: вставить ссылку, увидеть название, проверить. */
@Composable
private fun MusicLinkDialog(
    app: String,
    current: Music.Link?,
    currentName: String,
    onSave: (Music.Link, String) -> Unit,
    onClose: () -> Unit,
) {
    val ctx = LocalContext.current
    val accent = LocalAccent.current
    val name = Music.appName(app)
    var text by remember { mutableStateOf(current?.url ?: "") }
    val parsed = remember(text) { Music.parse(text) }
    val link = parsed?.takeIf { it.app == app }
    var title by remember { mutableStateOf(if (current != null) currentName else "") }
    var loading by remember { mutableStateOf(false) }
    val installed = remember { ExternalMusic.installed(ctx, if (app == Music.SPOTIFY) Music.SPOTIFY_PKG else Music.YTM_PKG) }
    LaunchedEffect(link?.url) {
        if (link == null) return@LaunchedEffect
        if (current != null && link.url == current.url && title.isNotBlank()) return@LaunchedEffect
        title = ""
        loading = true
        title = withContext(Dispatchers.IO) {
            runCatching { Http.get(link.oembed, "bylarik/1.0", "application/json") }
                .getOrNull()?.takeIf { it.code in 200..299 }?.let { Music.titleFrom(app, it.body) } ?: ""
        }
        loading = false
    }
    val maxH = (LocalConfiguration.current.screenHeightDp * 0.9f).dp
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp), contentAlignment = Alignment.Center) {
            CardBox(
                modifier = Modifier.heightIn(max = maxH),
                background = C.Sheet,
                border = C.Stroke,
                radius = 28.dp,
                padding = PaddingValues(start = 18.dp, end = 18.dp, top = 20.dp, bottom = 14.dp),
            ) {
                Column(
                    Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Txt(T.musicFrom(name), 20.sp, C.Text, FontWeight.SemiBold)
                    if (!installed) Txt(T.musicNotInstalled(name), 14.sp, C.AmberText, lineHeight = 19.sp)
                    Txt(T.musicHowTo(app), 14.sp, C.Text2, lineHeight = 20.sp)
                    InputField(text, { text = it }, T.musicLinkHint, Modifier.fillMaxWidth())
                    OutlineButton(T.musicPaste, height = 44.dp) {
                        val cm = ctx.getSystemService(ClipboardManager::class.java)
                        val clip = runCatching { cm?.primaryClip?.getItemAt(0)?.coerceToText(ctx)?.toString() }.getOrNull()
                        if (!clip.isNullOrBlank()) text = clip
                    }
                    when {
                        text.isBlank() -> {}
                        link != null -> Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Ic.check, null, tint = C.Mint, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Column(Modifier.weight(1f)) {
                                Txt(T.musicKind(link.kind), 14.sp, C.MintText, FontWeight.SemiBold)
                                val sub = when {
                                    title.isNotBlank() -> title
                                    loading -> T.musicLoadingTitle
                                    else -> null
                                }
                                if (sub != null) Txt(sub, 14.sp, C.Text, maxLines = 2)
                            }
                        }
                        parsed != null -> Txt(T.musicWrongApp(Music.appName(parsed.app), name), 14.sp, C.AmberText, lineHeight = 19.sp)
                        else -> Txt(T.musicBadLink(name), 14.sp, C.AmberText, lineHeight = 19.sp)
                    }
                    CardBox(background = C.Surface, border = C.StrokeDim) {
                        Row(verticalAlignment = Alignment.Top) {
                            Icon(Ic.warn, null, tint = accent, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(10.dp))
                            Txt(T.musicNote(Music.WAIT_SEC), 13.sp, C.Text2, lineHeight = 18.sp, modifier = Modifier.weight(1f))
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                if (link != null && installed) {
                    OutlineButton(T.musicCheck, height = 46.dp) { RingActivity.previewMusic(ctx, link.soundUri) }
                    Spacer(Modifier.height(8.dp))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlineButton(T.cancel, Modifier.weight(1f), height = 50.dp) { onClose() }
                    PrimaryButton(T.musicUse, Modifier.weight(1f), height = 50.dp, enabled = link != null) {
                        if (link != null) onSave(link, title)
                    }
                }
            }
        }
    }
}

@Composable
private fun PickRow(
    title: String,
    icon: ImageVector,
    selected: Boolean,
    playing: Boolean,
    onPlay: (() -> Unit)?,
    subtitle: String? = null,
    onClick: () -> Unit,
) {
    val accent = LocalAccent.current
    val shape = RoundedCornerShape(18.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clip(shape)
            .background(if (selected) C.Surface2 else C.Surface)
            .border(1.dp, if (selected) accent else C.StrokeDim, shape)
            .clickable(onClick = onClick)
            .padding(start = 14.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(22.dp).clip(CircleShape).border(2.dp, if (selected) accent else C.Muted, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            if (selected) Box(Modifier.size(10.dp).clip(CircleShape).background(accent))
        }
        Spacer(Modifier.width(12.dp))
        Icon(icon, null, tint = if (selected) accent else C.Text3, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Txt(title, 15.sp, C.Text, FontWeight.SemiBold, maxLines = 1)
            if (!subtitle.isNullOrBlank()) Txt(subtitle, 12.sp, C.Text3, maxLines = 1)
        }
        if (onPlay != null) {
            Box(
                Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(if (playing) accent else C.PurpleDeep)
                    .clickable(onClick = onPlay),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    if (playing) Ic.stop else Ic.play,
                    if (playing) T.stop else T.preview,
                    tint = if (playing) C.OnAccent else C.PurplePale,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}
