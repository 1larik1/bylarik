package ua.otboi.app.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.delay
import ua.otboi.app.alarm.Scheduler
import ua.otboi.app.data.Alarm
import ua.otboi.app.data.AlertRule
import ua.otboi.app.data.Fmt
import ua.otboi.app.i18n.T
import java.time.ZonedDateTime

/**
 * Отдельное окно «Во сколько вставать?»: колёсики или ввод с клавиатуры.
 * days нужен только для подписи «Завтра, среда · через 7 ч».
 */
@Composable
fun TimeDialog(hour: Int, minute: Int, days: Set<Int>, onDone: (Int, Int) -> Unit, onCancel: () -> Unit) {
    var h by remember { mutableIntStateOf(hour) }
    var m by remember { mutableIntStateOf(minute) }
    var typing by remember { mutableStateOf(false) }
    // В режиме ввода: что набрано. Пустое поле — значит, остаётся прежнее значение (видно бледной подсказкой).
    var hText by remember { mutableStateOf("") }
    var mText by remember { mutableStateOf("") }
    val hFocus = remember { FocusRequester() }
    val mFocus = remember { FocusRequester() }
    val accent = LocalAccent.current
    val d = LocalDigits.current

    val hVal = if (typing) hText.toIntOrNull() ?: h else h
    val mVal = if (typing) mText.toIntOrNull() ?: m else m
    val valid = hVal in 0..23 && mVal in 0..59

    fun switchTo(keyboard: Boolean) {
        if (keyboard == typing) return
        if (!keyboard && valid) {
            h = hVal
            m = mVal
        }
        hText = ""
        mText = ""
        typing = keyboard
    }

    LaunchedEffect(typing) {
        if (typing) {
            delay(150)
            runCatching { hFocus.requestFocus() }
        }
    }

    Dialog(onDismissRequest = onCancel, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxWidth().padding(horizontal = 20.dp), contentAlignment = Alignment.Center) {
            CardBox(
                background = C.Sheet,
                border = C.Stroke,
                radius = 28.dp,
                padding = PaddingValues(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 14.dp),
            ) {
                Txt(T.timeDialogTitle, 20.sp, C.Text, FontWeight.SemiBold)
                Spacer(Modifier.height(12.dp))
                // Переключатель «Колёсики / Ввести»
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(22.dp))
                        .background(C.Surface)
                        .border(1.dp, C.StrokeDim, RoundedCornerShape(22.dp))
                        .padding(4.dp),
                ) {
                    listOf(false to T.timeWheels, true to T.timeKeyboard).forEach { (kb, label) ->
                        val sel = typing == kb
                        Box(
                            Modifier
                                .weight(1f)
                                .height(38.dp)
                                .clip(RoundedCornerShape(19.dp))
                                .background(if (sel) accent else C.Surface)
                                .clickable { switchTo(kb) },
                            contentAlignment = Alignment.Center,
                        ) {
                            Txt(label, 14.sp, if (sel) C.OnAccent else C.Text2, FontWeight.SemiBold)
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))

                if (!typing) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                        Wheel(24, h) { h = it }
                        Text(
                            ":", color = accent, fontFamily = d.small, fontWeight = d.smallWeight,
                            fontSize = (44f * d.smallScale).fixedSp(), modifier = Modifier.padding(horizontal = 6.dp),
                        )
                        Wheel(60, m) { m = it }
                    }
                } else {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                        DigitField(
                            hText, Fmt.two(h), T.hoursWord, hFocus, ImeAction.Next,
                            onFocus = {
                                // Зашли в поле снова — набранное становится «прежним», поле чистое.
                                hText.toIntOrNull()?.takeIf { it in 0..23 }?.let { h = it }
                                hText = ""
                            },
                            onNext = { runCatching { mFocus.requestFocus() } },
                        ) { v ->
                            val before = hText
                            hText = v
                            // Две цифры часов — сразу к минутам.
                            if (v.length == 2 && before.length < 2) runCatching { mFocus.requestFocus() }
                        }
                        Text(
                            ":", color = accent, fontFamily = d.small, fontWeight = d.smallWeight,
                            fontSize = (52f * d.smallScale).fixedSp(), modifier = Modifier.padding(horizontal = 8.dp).padding(bottom = 22.dp),
                        )
                        DigitField(
                            mText, Fmt.two(m), T.minutesWord, mFocus, ImeAction.Done,
                            onFocus = {
                                mText.toIntOrNull()?.takeIf { it in 0..59 }?.let { m = it }
                                mText = ""
                            },
                            onNext = { if (valid) onDone(hVal, mVal) },
                        ) { v -> mText = v }
                    }
                    if (!valid) {
                        Spacer(Modifier.height(6.dp))
                        Txt(T.timeInvalid, 13.sp, C.RedText, align = TextAlign.Center, modifier = Modifier.fillMaxWidth(), lineHeight = 17.sp)
                    }
                }

                if (valid) {
                    val preview = Scheduler.nextTime(Alarm(0, hVal, mVal, days, true, AlertRule.AFTER_CLEAR), ZonedDateTime.now())
                    if (preview != null) {
                        Spacer(Modifier.height(10.dp))
                        Txt(
                            "${Fmt.dayWord(preview, ZonedDateTime.now())} · ${Fmt.until(preview.toInstant().toEpochMilli() - System.currentTimeMillis())}",
                            14.sp, C.Text2, align = TextAlign.Center, modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
                Spacer(Modifier.height(16.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlineButton(T.cancel, height = 50.dp, modifier = Modifier.weight(1f), onClick = onCancel)
                    PrimaryButton(T.done, height = 50.dp, modifier = Modifier.weight(1f), enabled = valid) {
                        onDone(hVal, mVal)
                    }
                }
            }
        }
    }
}

/**
 * Большое поле на две цифры. При нажатии оно очищается, прежнее значение видно бледной подсказкой:
 * так набор всегда идёт с чистого листа и не зависит от выделения текста.
 */
@Composable
private fun DigitField(
    value: String,
    hint: String,
    caption: String,
    focus: FocusRequester,
    ime: ImeAction,
    onFocus: () -> Unit,
    onNext: () -> Unit,
    onChange: (String) -> Unit,
) {
    val d = LocalDigits.current
    val accent = LocalAccent.current
    var focused by remember { mutableStateOf(false) }
    val style = TextStyle(
        color = C.Hero, fontFamily = d.small, fontWeight = d.smallWeight,
        fontSize = (52f * d.smallScale).fixedSp(), textAlign = TextAlign.Center,
    )
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier
                .width(112.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(C.Surface2)
                .border(2.dp, if (focused) accent else C.StrokeDim, RoundedCornerShape(18.dp))
                .padding(vertical = 10.dp),
            contentAlignment = Alignment.Center,
        ) {
            if (value.isEmpty()) Text(hint, style = style.copy(color = C.Muted), maxLines = 1)
            BasicTextField(
                value = value,
                onValueChange = { v -> onChange(v.filter { it.isDigit() }.take(2)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword, imeAction = ime),
                keyboardActions = KeyboardActions(onNext = { onNext() }, onDone = { onNext() }),
                textStyle = style,
                cursorBrush = SolidColor(accent),
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focus)
                    .semantics { contentDescription = caption }
                    .onFocusChanged { st ->
                        if (st.isFocused && !focused) onFocus()
                        focused = st.isFocused
                    },
            )
        }
        Spacer(Modifier.height(6.dp))
        Txt(caption, 12.sp, C.Text3)
    }
}

/** Барабан с цифрами (бесконечная прокрутка, доводка к центру). */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun Wheel(count: Int, value: Int, width: androidx.compose.ui.unit.Dp = 112.dp, onChange: (Int) -> Unit) {
    val d = LocalDigits.current
    val itemH = 64.dp
    val loops = 200
    val state = rememberLazyListState(initialFirstVisibleItemIndex = (loops / 2) * count + value)
    val fling = rememberSnapFlingBehavior(lazyListState = state)
    val itemPx = with(LocalDensity.current) { itemH.toPx() }
    val centered by remember {
        derivedStateOf {
            state.firstVisibleItemIndex + if (state.firstVisibleItemScrollOffset > itemPx / 2) 1 else 0
        }
    }
    LaunchedEffect(centered) { onChange(centered % count) }

    Box(Modifier.width(width).height(itemH * 3), contentAlignment = Alignment.Center) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(itemH)
                .clip(RoundedCornerShape(18.dp))
                .background(C.Surface2)
        )
        LazyColumn(
            state = state,
            flingBehavior = fling,
            contentPadding = PaddingValues(vertical = itemH),
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.fillMaxSize(),
        ) {
            items(count * loops) { i ->
                Box(Modifier.height(itemH).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Text(
                        Fmt.two(i % count),
                        color = if (i == centered) C.Hero else C.Muted,
                        fontFamily = d.small,
                        fontWeight = d.smallWeight,
                        fontSize = (44f * d.smallScale).fixedSp(),
                        maxLines = 1,
                    )
                }
            }
        }
    }
}
