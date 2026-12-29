package ua.otboi.app.ui

import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.graphics.drawable.toBitmap
import androidx.core.view.WindowCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import ua.otboi.app.alarm.ExternalMusic
import ua.otboi.app.alarm.Preview
import ua.otboi.app.data.Music
import ua.otboi.app.data.MusicItem
import ua.otboi.app.data.MusicLibrary
import ua.otboi.app.data.Sound
import ua.otboi.app.data.Store
import ua.otboi.app.i18n.T
import ua.otboi.app.net.Covers
import ua.otboi.app.net.Http

private const val TAB_MELODIES = ""

/**
 * «Сигнал будильника» на весь экран: вкладки «Мелодии», YouTube Music и Spotify, сверху — текущий выбор.
 * Нажал — выбрано, «назад» закрывает. Для таймера ([allowMusic] = false) — только мелодии.
 */
@Composable
fun SoundPicker(
    current: Sound,
    onPick: (Sound) -> Unit,
    onPhone: () -> Unit,
    onFile: () -> Unit,
    onClose: () -> Unit,
    allowMusic: Boolean = false,
    title: String = T.soundPickerTitle,
) {
    val ctx = LocalContext.current
    var playing by remember { mutableStateOf<String?>(null) }
    var tab by remember { mutableStateOf(if (allowMusic) current.music?.app ?: TAB_MELODIES else TAB_MELODIES) }
    var linkFor by remember { mutableStateOf<String?>(null) }
    var searchFor by remember { mutableStateOf<String?>(null) }
    val pick by rememberUpdatedState(onPick)
    val now by rememberUpdatedState(current)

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
    fun quiet() {
        Preview.stop()
        playing = null
    }
    fun toggle(uri: String) {
        if (playing == uri) {
            quiet()
        } else {
            playing = if (Preview.play(ctx, uri)) uri else null
        }
    }
    fun pickMusic(link: Music.Link, name: String) {
        quiet()
        pick(now.copy(uri = link.soundUri, name = name, file = false))
    }

    if (allowMusic) {
        // Пока окно открыто, музыка из «Поделиться» сразу становится выбранной.
        DisposableEffect(Unit) {
            MusicLibrary.pickers++
            onDispose { MusicLibrary.pickers-- }
        }
        LaunchedEffect(Unit) {
            // Музыка, выбранная в прошлых версиях, тоже попадает в список.
            now.music?.let { if (MusicLibrary.find(it.url) == null) MusicLibrary.add(it, now.name) }
            Store.music.value.filter { !it.complete }.take(8).forEach { m -> m.link?.let { MusicLibrary.refresh(it) } }
            MusicLibrary.shared.collect { url ->
                val link = url?.let { Music.parse(it) } ?: return@collect
                MusicLibrary.shared.value = null
                linkFor = null
                searchFor = null
                tab = link.app
                pickMusic(link, MusicLibrary.find(link.url)?.title ?: "")
            }
        }
    }

    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        FullScreenWindow()
        Box(Modifier.fillMaxSize().background(C.Bg).systemBarsPadding()) {
            Column(Modifier.fillMaxSize()) {
                Box(Modifier.padding(start = 12.dp, top = 8.dp)) {
                    IconTap(Ic.back, T.back, C.Text) {
                        quiet()
                        onClose()
                    }
                }
                Txt(title, 28.sp, C.Text, FontWeight.Medium, modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 18.dp, bottom = 18.dp))
                if (allowMusic) {
                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        SourceTab(T.tabMelodies, null, Ic.bell, tab == TAB_MELODIES) { tab = TAB_MELODIES }
                        for (app in listOf(Music.YTM, Music.SPOTIFY)) {
                            SourceTab(Music.appName(app), rememberAppIcon(Music.pkg(app)), Ic.music, tab == app) {
                                quiet()
                                tab = app
                            }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                }
                if (tab == TAB_MELODIES) {
                    MelodyList(
                        current = current,
                        playing = playing,
                        onToggle = { toggle(it) },
                        onPick = onPick,
                        onPhone = {
                            quiet()
                            onPhone()
                        },
                        onFile = {
                            quiet()
                            onFile()
                        },
                        onVibration = {
                            quiet()
                            onPick(current.copy(uri = Sound.NONE, name = "", vibrate = true, file = false))
                        },
                        modifier = Modifier.weight(1f),
                    )
                } else {
                    MusicList(
                        app = tab,
                        current = current,
                        onPick = { item, link -> pickMusic(link, item.title) },
                        onPaste = {
                            val link = clipboardLink(ctx)
                            if (link == null) {
                                linkFor = tab
                            } else {
                                MusicLibrary.add(link)
                                tab = link.app
                                pickMusic(link, MusicLibrary.find(link.url)?.title ?: "")
                            }
                        },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            if (tab != TAB_MELODIES) {
                Box(
                    Modifier
                        .align(Alignment.BottomEnd)
                        .padding(20.dp)
                        .size(64.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(LocalAccent.current)
                        .clickable { searchFor = tab },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Ic.search, T.musicSearch, tint = C.OnAccent, modifier = Modifier.size(26.dp))
                }
            }
        }
    }
    linkFor?.let { app ->
        MusicLinkDialog(
            app = app,
            current = current.music?.takeIf { it.app == app },
            currentName = current.name,
            onSave = { link, name ->
                MusicLibrary.add(link, name)
                pickMusic(link, name)
                linkFor = null
            },
            onClose = { linkFor = null },
        )
    }
    searchFor?.let { app -> MusicSearchDialog(app) { searchFor = null } }
}

/** Окно на весь экран: и под строкой состояния, без затемнения вокруг. */
@Composable
private fun FullScreenWindow() {
    val view = LocalView.current
    val light = Th.p.light
    SideEffect {
        val w = (view.parent as? DialogWindowProvider)?.window ?: return@SideEffect
        w.setLayout(android.view.WindowManager.LayoutParams.MATCH_PARENT, android.view.WindowManager.LayoutParams.MATCH_PARENT)
        w.setDimAmount(0f)
        w.addFlags(android.view.WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN)
        // Обычное окно-диалог Android держит между строкой состояния и кнопками — это занимает весь экран.
        w.attributes = w.attributes.apply {
            if (android.os.Build.VERSION.SDK_INT >= 30) fitInsetsTypes = 0
            if (android.os.Build.VERSION.SDK_INT >= 28) {
                layoutInDisplayCutoutMode = android.view.WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
        WindowCompat.getInsetsController(w, view).apply {
            isAppearanceLightStatusBars = light
            isAppearanceLightNavigationBars = light
        }
    }
}

/** Ссылка на музыку из буфера обмена (или null). */
private fun clipboardLink(ctx: Context): Music.Link? {
    val cm = ctx.getSystemService(ClipboardManager::class.java)
    val text = runCatching { cm?.primaryClip?.getItemAt(0)?.coerceToText(ctx)?.toString() }.getOrNull() ?: return null
    return Music.parse(text)
}

private fun openApp(ctx: Context, app: String) {
    val i = ctx.packageManager.getLaunchIntentForPackage(Music.pkg(app)) ?: return
    runCatching { ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}

private fun openIn(ctx: Context, app: String, uri: String) {
    val i = Intent(Intent.ACTION_VIEW, Uri.parse(uri)).setPackage(Music.pkg(app)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    if (runCatching { ctx.startActivity(i) }.isFailure) openApp(ctx, app)
}

/** Значок установленного приложения — берём у самого телефона. */
@Composable
fun rememberAppIcon(pkg: String): ImageBitmap? {
    val ctx = LocalContext.current
    return remember(pkg) {
        runCatching { ctx.packageManager.getApplicationIcon(pkg).toBitmap(96, 96).asImageBitmap() }.getOrNull()
    }
}

@Composable
private fun SourceTab(label: String, picture: ImageBitmap?, icon: ImageVector, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier
            .height(44.dp)
            .clip(RoundedCornerShape(22.dp))
            .background(if (selected) C.PurpleDeep else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (picture != null) {
            Image(picture, null, modifier = Modifier.size(22.dp).clip(CircleShape))
        } else {
            Icon(icon, null, tint = if (selected) C.PurplePale else C.Text2, modifier = Modifier.size(19.dp))
        }
        Spacer(Modifier.width(7.dp))
        Txt(label, 14.sp, if (selected) C.PurplePale else C.Text, FontWeight.Medium, maxLines = 1)
    }
}

@Composable
private fun IconTap(icon: ImageVector, description: String, tint: Color, rotate: Float = 0f, onClick: () -> Unit) {
    Box(
        Modifier.size(44.dp).clip(CircleShape).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, description, tint = tint, modifier = Modifier.size(22.dp).rotate(rotate))
    }
}

@Composable
private fun ListLabel(text: String) {
    SectionLabel(text, Modifier.padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 8.dp))
}

/** Строка списка: картинка, название, подпись, галочка у выбранного. */
@Composable
fun SoundRow(
    title: String,
    subtitle: String?,
    selected: Boolean,
    onClick: () -> Unit,
    picture: @Composable () -> Unit,
    trailing: (@Composable () -> Unit)? = null,
) {
    val accent = LocalAccent.current
    Row(
        Modifier
            .fillMaxWidth()
            .background(if (selected) C.Surface2 else Color.Transparent)
            .clickable(onClick = onClick)
            .heightIn(min = 72.dp)
            .padding(start = 20.dp, end = 10.dp, top = 9.dp, bottom = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        picture()
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Txt(title, 16.sp, C.Text, FontWeight.Medium, maxLines = 1)
            if (!subtitle.isNullOrBlank()) Txt(subtitle, 13.sp, C.Text2, maxLines = 1)
        }
        if (selected) {
            Spacer(Modifier.width(10.dp))
            Box(Modifier.size(24.dp).clip(CircleShape).background(accent), contentAlignment = Alignment.Center) {
                Icon(Ic.check, null, tint = C.OnAccent, modifier = Modifier.size(15.dp))
            }
        }
        if (trailing != null) trailing() else Spacer(Modifier.width(10.dp))
    }
}

/** Квадрат со значком; если есть что послушать — на нём «играть» и «стоп». */
@Composable
private fun IconTile(icon: ImageVector, active: Boolean, description: String? = null, onClick: (() -> Unit)? = null) {
    val accent = LocalAccent.current
    Box(
        Modifier
            .size(52.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (active) accent else C.PurpleDeep)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, description, tint = if (active) C.OnAccent else C.PurplePale, modifier = Modifier.size(20.dp))
    }
}

/** Обложка песни; пока не загрузилась — ноты. */
@Composable
fun CoverTile(url: String, side: Dp = 52.dp) {
    val ctx = LocalContext.current
    val img by produceState(Covers.cached(url), url) { value = Covers.load(ctx.applicationContext, url) }
    Box(
        Modifier.size(side).clip(RoundedCornerShape(8.dp)).background(C.PurpleDeep),
        contentAlignment = Alignment.Center,
    ) {
        val b = img
        if (b != null) {
            Image(b, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        } else {
            Icon(Ic.music, null, tint = C.PurplePale, modifier = Modifier.size(side * 0.4f))
        }
    }
}

@Composable
private fun MelodyList(
    current: Sound,
    playing: String?,
    onToggle: (String) -> Unit,
    onPick: (Sound) -> Unit,
    onPhone: () -> Unit,
    onFile: () -> Unit,
    onVibration: () -> Unit,
    modifier: Modifier,
) {
    val phone = !current.vibrationOnly && !current.file && current.builtin == null && current.music == null
    val music = current.music
    LazyColumn(modifier.fillMaxWidth(), contentPadding = PaddingValues(bottom = 28.dp)) {
        item("current") {
            ListLabel(T.soundCurrent)
            val item = music?.let { MusicLibrary.find(it.url) }
            SoundRow(
                title = current.displayName,
                subtitle = when {
                    music != null -> Music.appName(music.app)
                    current.builtin != null -> "bylarik"
                    current.file -> T.soundFromFile
                    phone && current.uri.isNotBlank() -> T.soundFromPhone
                    else -> null
                },
                selected = true,
                onClick = { if (!current.vibrationOnly && music == null) onToggle(current.uri) },
                picture = {
                    when {
                        music != null -> CoverTile(item?.cover ?: "")
                        current.vibrationOnly -> IconTile(Ic.vibrate, false)
                        else -> PlayTile(playing == current.uri) { onToggle(current.uri) }
                    }
                },
            )
        }
        item("own") { ListLabel(T.soundBuiltIn) }
        items(Sound.melodies.size, key = { Sound.melodies[it] }) { i ->
            val id = Sound.melodies[i]
            val uri = Sound.BUILTIN + id
            SoundRow(
                title = T.melodyName(id),
                subtitle = null,
                selected = current.uri == uri,
                onClick = {
                    onPick(current.copy(uri = uri, name = "", file = false))
                    if (playing != uri) onToggle(uri)
                },
                picture = { PlayTile(playing == uri) { onToggle(uri) } },
            )
        }
        item("other") {
            ListLabel(T.soundOther)
            SoundRow(
                title = T.soundFromPhone,
                subtitle = if (phone) current.displayName else null,
                selected = phone,
                onClick = onPhone,
                picture = { IconTile(Ic.music, false) },
            )
            SoundRow(
                title = T.soundFromFile,
                subtitle = if (current.file) current.displayName else null,
                selected = current.file && !current.vibrationOnly,
                onClick = onFile,
                picture = { IconTile(Ic.folder, false) },
            )
            SoundRow(
                title = T.soundVibrationOnly,
                subtitle = null,
                selected = current.vibrationOnly,
                onClick = onVibration,
                picture = { IconTile(Ic.vibrate, false) },
            )
        }
    }
}

@Composable
private fun PlayTile(on: Boolean, onClick: () -> Unit) {
    IconTile(if (on) Ic.stop else Ic.play, on, if (on) T.stop else T.preview, onClick)
}

@Composable
private fun MusicList(
    app: String,
    current: Sound,
    onPick: (MusicItem, Music.Link) -> Unit,
    onPaste: () -> Unit,
    modifier: Modifier,
) {
    val ctx = LocalContext.current
    val name = Music.appName(app)
    val all by Store.music.collectAsState()
    val mine = all.filter { it.link?.app == app }
    val chosen = current.music?.takeIf { it.app == app }
    val installed = remember(app) { ExternalMusic.installed(ctx, Music.pkg(app)) }

    @Composable
    fun MusicRow(m: MusicItem, link: Music.Link, selected: Boolean) {
        SoundRow(
            title = m.title.ifBlank { if (selected && current.name.isNotBlank()) current.name else T.musicKind(link.kind) },
            subtitle = m.artist.ifBlank { T.musicKind(link.kind) },
            selected = selected,
            onClick = { onPick(m, link) },
            picture = { CoverTile(m.cover) },
            trailing = {
                var menu by remember { mutableStateOf(false) }
                Box {
                    IconTap(Ic.dots, T.musicActions, C.Text2, rotate = 90f) { menu = true }
                    DropdownMenu(menu, onDismissRequest = { menu = false }, containerColor = C.Surface2) {
                        if (installed) {
                            MenuItem(T.musicCheck) {
                                menu = false
                                RingActivity.previewMusic(ctx, link.soundUri)
                            }
                            MenuItem(T.musicOpenApp(name)) {
                                menu = false
                                openIn(ctx, app, link.url)
                            }
                        }
                        MenuItem(T.musicRemove) {
                            menu = false
                            Store.removeMusic(m.url)
                        }
                    }
                }
            },
        )
    }

    LazyColumn(modifier.fillMaxWidth(), contentPadding = PaddingValues(bottom = 110.dp)) {
        if (!installed) {
            item("missing") {
                CardBox(Modifier.padding(horizontal = 20.dp, vertical = 8.dp), background = C.AmberBg, border = C.AmberBg) {
                    Txt(T.musicNotInstalled(name), 14.sp, C.AmberText, lineHeight = 19.sp)
                }
            }
        }
        if (chosen != null) {
            item("current") {
                ListLabel(T.soundCurrent)
                MusicRow(all.firstOrNull { it.url == chosen.url } ?: MusicItem(chosen.url, current.name), chosen, true)
            }
        }
        item("mine") {
            ListLabel(T.musicMine)
            if (mine.isEmpty()) {
                Txt(T.musicEmpty, 14.sp, C.Text2, lineHeight = 20.sp, modifier = Modifier.padding(horizontal = 20.dp))
            }
        }
        items(mine.size, key = { mine[it].url }) { i ->
            val m = mine[i]
            m.link?.let { MusicRow(m, it, it.url == chosen?.url) }
        }
        item("add") {
            ListLabel(T.musicAdd)
            Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Txt(T.musicShareHint(name), 14.sp, C.Text2, lineHeight = 20.sp)
                if (installed) PrimaryButton(T.musicOpenApp(name), height = 48.dp) { openApp(ctx, app) }
                OutlineButton(T.musicPasteLink, height = 48.dp, onClick = onPaste)
                Txt(T.musicNote(Music.WAIT_SEC), 12.sp, C.Text3, lineHeight = 17.sp)
            }
        }
    }
}

@Composable
private fun MenuItem(text: String, onClick: () -> Unit) {
    DropdownMenuItem(text = { Txt(text, 15.sp, C.Text) }, onClick = onClick)
}

/** Поиск: своего каталога у нас нет, поэтому открываем поиск в самом Spotify / YouTube Music. */
@Composable
private fun MusicSearchDialog(app: String, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val name = Music.appName(app)
    val installed = remember { ExternalMusic.installed(ctx, Music.pkg(app)) }
    var q by remember { mutableStateOf("") }
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp), contentAlignment = Alignment.Center) {
            CardBox(
                background = C.Sheet,
                border = C.Stroke,
                radius = 28.dp,
                padding = PaddingValues(start = 18.dp, end = 18.dp, top = 20.dp, bottom = 16.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Txt(T.musicSearchTitle(name), 20.sp, C.Text, FontWeight.SemiBold)
                    InputField(q, { q = it.take(80) }, T.musicSearchHint, Modifier.fillMaxWidth(), leading = Ic.search)
                    Txt(
                        if (installed) T.musicSearchNote(name) else T.musicNotInstalled(name),
                        13.sp, if (installed) C.Text2 else C.AmberText, lineHeight = 18.sp,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlineButton(T.cancel, Modifier.weight(1f), height = 50.dp, onClick = onClose)
                        PrimaryButton(T.musicSearchGo, Modifier.weight(1f), height = 50.dp, enabled = installed && q.isNotBlank()) {
                            openIn(ctx, app, Music.searchUri(app, q))
                            onClose()
                        }
                    }
                }
            }
        }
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
    val installed = remember { ExternalMusic.installed(ctx, Music.pkg(app)) }
    LaunchedEffect(link?.url) {
        if (link == null) return@LaunchedEffect
        if (current != null && link.url == current.url && title.isNotBlank()) return@LaunchedEffect
        title = ""
        loading = true
        title = withContext(Dispatchers.IO) {
            runCatching { Http.get(link.oembed, "bylarik/1.0", "application/json") }
                .getOrNull()?.takeIf { it.code in 200..299 }?.let { Music.titleFrom(app, it.body, withAuthor = false) } ?: ""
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
