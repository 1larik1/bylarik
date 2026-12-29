package ua.otboi.app.ui

import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.SystemBarStyle
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ua.otboi.app.data.Alarm
import ua.otboi.app.data.Music
import ua.otboi.app.data.MusicItem
import ua.otboi.app.data.MusicLibrary
import ua.otboi.app.data.Store
import ua.otboi.app.i18n.T

/**
 * «Поделиться» → bylarik из Spotify или YouTube Music. Если открыто окно «Сигнал будильника» — музыка сразу
 * выбирается там; если нет — маленькое окно: на какой будильник её поставить.
 */
class ShareActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ua.otboi.app.i18n.L.init(this)
        val text = listOfNotNull(
            intent?.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString(),
            intent?.getCharSequenceExtra(Intent.EXTRA_SUBJECT)?.toString(),
        ).joinToString(" ").take(4_000)
        val link = Music.parse(text)
        if (link == null) {
            Toast.makeText(this, T.shareNotMusic, Toast.LENGTH_LONG).show()
            finish()
            return
        }
        if (savedInstanceState == null) MusicLibrary.add(link)
        if (MusicLibrary.pickers > 0) {
            MusicLibrary.shared.value = link.url
            startActivity(
                Intent(this, MainActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            )
            finish()
            return
        }
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        setContent { OtboiTheme { ShareSheet(link) { finish() } } }
    }
}

@Composable
private fun ShareSheet(link: Music.Link, onClose: () -> Unit) {
    val alarms by Store.alarms.collectAsState()
    val library by Store.music.collectAsState()
    val item = library.firstOrNull { it.url == link.url } ?: MusicItem(link.url)
    // Какой звук стоял до этого — чтобы повторное нажатие вернуло его.
    val before = remember { mutableStateMapOf<Long, ua.otboi.app.data.Sound>() }

    fun toggle(a: Alarm) {
        val on = a.sound.music?.url == link.url
        val old = before[a.id]
        when {
            !on -> {
                before[a.id] = a.sound
                Store.upsertAlarm(a.copy(sound = a.sound.copy(uri = link.soundUri, name = item.title, file = false)))
            }
            old != null -> Store.upsertAlarm(a.copy(sound = old))
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.6f))
            .clickable(remember { MutableInteractionSource() }, indication = null, onClick = onClose),
        contentAlignment = Alignment.BottomCenter,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .heightIn(max = 620.dp)
                .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                .background(C.Sheet)
                .clickable(remember { MutableInteractionSource() }, indication = null) {}
                .navigationBarsPadding()
                .padding(top = 22.dp, bottom = 16.dp),
        ) {
            Row(Modifier.padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                CoverTile(item.cover, 64.dp)
                Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f)) {
                    Txt(T.shareAdded, 13.sp, C.MintText, FontWeight.SemiBold)
                    Txt(item.title.ifBlank { T.musicKind(link.kind) }, 18.sp, C.Text, FontWeight.SemiBold, maxLines = 2)
                    Txt(item.artist.ifBlank { Music.appName(link.app) }, 13.sp, C.Text2, maxLines = 1)
                }
            }
            Spacer(Modifier.height(18.dp))
            SectionLabel(T.shareSetFor, Modifier.padding(horizontal = 20.dp, vertical = 6.dp))
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                if (alarms.isEmpty()) {
                    Txt(T.shareNoAlarms, 14.sp, C.Text2, lineHeight = 20.sp, modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp))
                }
                alarms.forEach { a ->
                    SoundRow(
                        title = a.title,
                        subtitle = a.daysText + " · " + a.sound.displayName,
                        selected = a.sound.music?.url == link.url,
                        onClick = { toggle(a) },
                        picture = {
                            val m = a.sound.music?.let { x -> library.firstOrNull { it.url == x.url } }
                            CoverTile(m?.cover ?: "", 44.dp)
                        },
                    )
                }
            }
            Spacer(Modifier.height(14.dp))
            PrimaryButton(T.done, Modifier.padding(horizontal = 20.dp), height = 52.dp, onClick = onClose)
        }
    }
}
