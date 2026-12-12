package ua.otboi.app.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.SystemClock
import android.text.SpannableString
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.text.style.StrikethroughSpan
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import ua.otboi.app.OtboiApp
import ua.otboi.app.R
import ua.otboi.app.alarm.Scheduler
import ua.otboi.app.data.Fmt
import ua.otboi.app.data.Live
import ua.otboi.app.data.Places
import ua.otboi.app.data.Status
import ua.otboi.app.data.Store
import ua.otboi.app.i18n.T
import ua.otboi.app.ui.MainActivity
import ua.otboi.app.ui.Palette
import ua.otboi.app.ui.Palettes
import java.time.format.TextStyle

/** Виджет на главном экране: часы, дата, статус тревоги и ближайший будильник. */
class ClockWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        Widgets.render(context, manager, ids)
        Widgets.schedule(context)
    }

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: Bundle) {
        Widgets.render(context, manager, intArrayOf(id))
    }

    override fun onEnabled(context: Context) {
        Widgets.schedule(context)
    }

    override fun onDisabled(context: Context) {
        Widgets.cancel(context)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        when (intent.action) {
            Widgets.ACTION_REFRESH -> Widgets.refresh(context, goAsync(), force = true)
            Widgets.ACTION_TICK -> Widgets.refresh(context, goAsync(), force = false)
        }
    }
}

/**
 * Всё про виджет. Часы и дату рисует сама система (TextClock), поэтому раз в минуту
 * приложению просыпаться не нужно. Статус тревоги обновляется:
 *  - когда меняются будильники, настройки, ожидание отбоя или результат проверки;
 *  - по нажатию на статус;
 *  - раз в 15 минут (в экономном режиме — раз в 30), но только пока телефон и так не спит:
 *    будильник Android без пробуждения, ночью с выключенным экраном он ничего не делает.
 */
object Widgets {
    const val ACTION_REFRESH = "ua.otboi.app.widget.REFRESH"
    const val ACTION_TICK = "ua.otboi.app.widget.TICK"

    /** Статус старше этого не показываем: лучше «Обновить», чем устаревшее «тревоги нет». */
    private const val FRESH_MS = 30L * 60 * 1000

    /** Плановую проверку пропускаем, если проверяли совсем недавно (например, приложение открыто). */
    private const val RECENT_MS = 10L * 60 * 1000

    @Volatile
    private var checking = false

    private fun component(ctx: Context) = ComponentName(ctx, ClockWidget::class.java)

    fun ids(ctx: Context): IntArray = try {
        AppWidgetManager.getInstance(ctx).getAppWidgetIds(component(ctx)) ?: IntArray(0)
    } catch (_: Exception) {
        IntArray(0)
    }

    fun hasAny(ctx: Context): Boolean = ids(ctx).isNotEmpty()

    /** Умеет ли launcher добавить виджет по кнопке из приложения. */
    fun canPin(ctx: Context): Boolean = try {
        AppWidgetManager.getInstance(ctx).isRequestPinAppWidgetSupported
    } catch (_: Exception) {
        false
    }

    /** Попросить launcher добавить виджет (он сам покажет окно подтверждения). */
    fun requestPin(ctx: Context): Boolean = try {
        AppWidgetManager.getInstance(ctx).requestPinAppWidget(component(ctx), null, null)
    } catch (_: Exception) {
        false
    }

    /** Перерисовать все виджеты (если они есть). */
    fun update(ctx: Context) {
        val ids = ids(ctx)
        if (ids.isEmpty()) return
        render(ctx, AppWidgetManager.getInstance(ctx), ids)
    }

    fun render(ctx: Context, manager: AppWidgetManager, ids: IntArray) {
        for (id in ids) {
            try {
                manager.updateAppWidget(id, build(ctx.applicationContext, manager.getAppWidgetOptions(id)))
            } catch (_: Exception) {
            }
        }
    }

    /** Размер виджета в dp (в портретной ориентации ширина — MIN_WIDTH, высота — MAX_HEIGHT). */
    private fun size(options: Bundle?): Pair<Int, Int> {
        val w = options?.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0) ?: 0
        val h = options?.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 0) ?: 0
        return w to h
    }

    /**
     * Размер цифр прямоугольного виджета: в низком — поменьше, чтобы влезла строка с будильником,
     * в высоком — крупнее, чтобы не было пустоты; в узком — чтобы не налезали на статус.
     */
    private fun rectClock(w: Int, h: Int): Float {
        if (h <= 0) return 46f
        var size = ((h - 76) / 1.2f).coerceIn(34f, 80f)
        if (w > 0) size = size.coerceAtMost(w * 0.3f)
        return size.coerceAtLeast(28f)
    }

    /** Круг вписан в меньшую сторону виджета. */
    private fun roundDiameter(w: Int, h: Int): Int = when {
        w > 0 && h > 0 -> minOf(w, h)
        else -> 150
    }

    /** Проверить тревогу и перерисовать. force — по нажатию; иначе плановая (пропускаем, если данные свежие). */
    fun refresh(ctx: Context, pending: BroadcastReceiver.PendingResult?, force: Boolean) {
        val app = ctx.applicationContext
        val s = Store.settings.value
        val r = Store.reading.value
        val recent = r != null && r.status != Status.UNKNOWN && System.currentTimeMillis() - r.at < RECENT_MS
        // Пока ждём отбоя, тревогу и так проверяет служба будильника.
        if (s.stateId <= 0 || checking || Store.waiting.value != null || (!force && recent)) {
            update(app)
            pending?.finish()
            return
        }
        checking = true
        update(app)
        OtboiApp.scope.launch {
            try {
                withTimeoutOrNull(20_000L) { Live.check(app) }
            } catch (_: Exception) {
            } finally {
                checking = false
                update(app)
                pending?.finish()
            }
        }
    }

    private fun tickIntent(ctx: Context): PendingIntent = PendingIntent.getBroadcast(
        ctx, 202,
        Intent(ctx, ClockWidget::class.java).setAction(ACTION_TICK),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    /** Плановое обновление статуса. ELAPSED_REALTIME (без _WAKEUP) — спящий телефон не будит. */
    fun schedule(ctx: Context) {
        val am = ctx.getSystemService(AlarmManager::class.java) ?: return
        val every = if (Store.settings.value.economy) AlarmManager.INTERVAL_HALF_HOUR else AlarmManager.INTERVAL_FIFTEEN_MINUTES
        try {
            am.setInexactRepeating(AlarmManager.ELAPSED_REALTIME, SystemClock.elapsedRealtime() + every, every, tickIntent(ctx))
        } catch (_: Exception) {
        }
    }

    fun cancel(ctx: Context) {
        ctx.getSystemService(AlarmManager::class.java)?.cancel(tickIntent(ctx))
    }

    private fun openApp(ctx: Context): PendingIntent {
        val intent = (ctx.packageManager.getLaunchIntentForPackage(ctx.packageName) ?: Intent(ctx, MainActivity::class.java))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return PendingIntent.getActivity(ctx, 200, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    private fun refreshIntent(ctx: Context): PendingIntent = PendingIntent.getBroadcast(
        ctx, 201,
        Intent(ctx, ClockWidget::class.java).setAction(ACTION_REFRESH),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private fun Long.argb(): Int = toInt()

    private class Chip(val text: CharSequence, val color: Int, val bg: Int)

    private fun dotted(label: String, dot: Int, text: Int, bg: Int): Chip {
        val sb = SpannableStringBuilder("● ").append(label)
        sb.setSpan(ForegroundColorSpan(dot), 0, 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        return Chip(sb, text, bg)
    }

    private fun chip(p: Palette, now: Long): Chip {
        val s = Store.settings.value
        val r = Store.reading.value
        val fresh = r != null && r.status != Status.UNKNOWN && now - r.at < FRESH_MS
        return when {
            s.stateId <= 0 -> Chip(T.wPickPlace, p.text2.argb(), R.drawable.widget_chip_grey)
            checking -> Chip(T.checking, p.text2.argb(), R.drawable.widget_chip_grey)
            fresh && Live.isAlertForMe(r, s) -> dotted(T.statusAlert(""), p.red.argb(), p.redText.argb(), R.drawable.widget_chip_red)
            fresh && r!!.status == Status.PARTIAL -> dotted(T.statusNearby, p.amber.argb(), p.amberText.argb(), R.drawable.widget_chip_amber)
            fresh -> dotted(T.statusClear, p.mint.argb(), p.mintText.argb(), R.drawable.widget_chip_mint)
            Store.waiting.value != null -> dotted(T.statusAlert(""), p.red.argb(), p.redText.argb(), R.drawable.widget_chip_red)
            else -> Chip(T.refresh, p.text2.argb(), R.drawable.widget_chip_grey)
        }
    }

    private fun ringColor(p: Palette, now: Long): Int {
        val s = Store.settings.value
        val r = Store.reading.value
        val fresh = r != null && r.status != Status.UNKNOWN && now - r.at < FRESH_MS
        return when {
            fresh && Live.isAlertForMe(r, s) -> p.red.argb()
            fresh && r!!.status == Status.PARTIAL -> p.amber.argb()
            Store.waiting.value != null -> p.red.argb()
            else -> p.accent.argb()
        }
    }

    /** Виды виджета: id хранится в настройках (widgetShape). */
    val styles = listOf("rect", "round", "big", "line", "alarm")

    fun styleOf(id: String): String = if (id in styles) id else "rect"

    private fun build(ctx: Context, options: Bundle?): RemoteViews {
        val s = Store.settings.value
        val p = Palettes.byId(s.themeId)
        val now = System.currentTimeMillis()
        val style = styleOf(s.widgetShape)
        val (w0, h0) = size(options)
        val layout = when (style) {
            "round" -> R.layout.widget_round
            "big" -> R.layout.widget_big
            "line" -> R.layout.widget_line
            "alarm" -> R.layout.widget_alarm
            else -> R.layout.widget_clock
        }
        val v = RemoteViews(ctx.packageName, layout)

        v.setTextColor(R.id.w_clock, p.hero.argb())
        v.setTextColor(R.id.w_date, p.text2.argb())
        if (style != "big") {
            v.setInt(R.id.w_bg, "setColorFilter", p.sheet.argb())
            v.setInt(R.id.w_bg, "setImageAlpha", 245)
        }
        val c = chip(p, now)
        val datePattern = "EEEE, " + T.dayMonthPattern
        when (style) {
            "round" -> {
                val d = roundDiameter(w0, h0)
                v.setInt(R.id.w_border, "setColorFilter", ringColor(p, now))
                v.setTextViewTextSize(R.id.w_clock, TypedValue.COMPLEX_UNIT_DIP, (d * 0.25f).coerceIn(26f, 64f))
                v.setTextViewText(R.id.w_status, c.text)
                v.setTextColor(R.id.w_status, c.color)
            }
            "big" -> {
                // На обоях: белые цифры с тенью, статус — просто цветной точкой и словом.
                val size = when {
                    h0 > 0 && w0 > 0 -> minOf((h0 - 50) * 0.75f, w0 * 0.3f)
                    else -> 72f
                }.coerceIn(40f, 110f)
                v.setTextViewTextSize(R.id.w_clock, TypedValue.COMPLEX_UNIT_DIP, size)
                v.setTextColor(R.id.w_clock, 0xFFFFFFFF.toInt())
                v.setTextColor(R.id.w_date, 0xFFFFFFFF.toInt())
                v.setCharSequence(R.id.w_date, "setFormat12Hour", datePattern)
                v.setCharSequence(R.id.w_date, "setFormat24Hour", datePattern)
                v.setTextViewText(R.id.w_status, c.text)
                v.setTextColor(R.id.w_status, if (c.bg == R.drawable.widget_chip_grey) 0xFFFFFFFF.toInt() else c.color)
            }
            "line" -> {
                v.setInt(R.id.w_border, "setColorFilter", p.stroke.argb())
                val size = if (h0 > 0) (h0 * 0.42f).coerceIn(22f, 34f) else 30f
                v.setTextViewTextSize(R.id.w_clock, TypedValue.COMPLEX_UNIT_DIP, size)
                v.setTextViewText(R.id.w_status, c.text)
                v.setTextColor(R.id.w_status, c.color)
                v.setInt(R.id.w_status, "setBackgroundResource", c.bg)
                // В узкой строке статус не помещается — оставляем часы и будильник.
                v.setViewVisibility(R.id.w_status, if (w0 in 1..249) View.GONE else View.VISIBLE)
            }
            "alarm" -> {
                v.setInt(R.id.w_border, "setColorFilter", p.stroke.argb())
                val size = if (h0 > 0) ((h0 - 70) * 0.8f).coerceIn(30f, 72f) else 46f
                v.setTextViewTextSize(R.id.w_alarm, TypedValue.COMPLEX_UNIT_DIP, if (w0 > 0) size.coerceAtMost(w0 * 0.3f) else size)
                v.setTextColor(R.id.w_clock, p.text.argb())
                v.setCharSequence(R.id.w_date, "setFormat12Hour", datePattern)
                v.setCharSequence(R.id.w_date, "setFormat24Hour", datePattern)
                v.setTextViewText(R.id.w_status, c.text)
                v.setTextColor(R.id.w_status, c.color)
                v.setInt(R.id.w_status, "setBackgroundResource", c.bg)
            }
            else -> {
                v.setInt(R.id.w_border, "setColorFilter", p.stroke.argb())
                v.setTextViewTextSize(R.id.w_clock, TypedValue.COMPLEX_UNIT_DIP, rectClock(w0, h0))
                v.setCharSequence(R.id.w_date, "setFormat12Hour", datePattern)
                v.setCharSequence(R.id.w_date, "setFormat24Hour", datePattern)
                v.setTextViewText(R.id.w_status, c.text)
                v.setTextColor(R.id.w_status, c.color)
                v.setInt(R.id.w_status, "setBackgroundResource", c.bg)
            }
        }

        // Строка про будильник. В виде «Будильник» время будильника — главное, хвост без точки.
        val big = style == "alarm"
        val sep = if (big) "" else " · "
        val onWall = style == "big"
        val textMain = if (onWall) 0xFFFFFFFF.toInt() else p.text.argb()
        val textSub = if (onWall) 0xFFFFFFFF.toInt() else p.text2.argb()
        val gap = (6 * ctx.resources.displayMetrics.density).toInt()
        val w = Store.waiting.value
        val next = Scheduler.next(Store.alarms.value, Fmt.zoned(now))
        val sn = Store.snoozed.value?.takeIf { it.at > now }
        val kicker: String
        when {
            w != null -> {
                kicker = T.wakeDelayed
                v.setImageViewResource(R.id.w_icon, R.drawable.ic_w_hourglass)
                v.setInt(R.id.w_icon, "setColorFilter", p.redText.argb())
                v.setViewVisibility(R.id.w_alarm, View.VISIBLE)
                val struck = SpannableString(w.time)
                struck.setSpan(StrikethroughSpan(), 0, struck.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                v.setTextViewText(R.id.w_alarm, struck)
                v.setTextColor(R.id.w_alarm, textSub)
                v.setTextViewText(R.id.w_tail, sep + T.wWaiting)
                v.setTextColor(R.id.w_tail, p.redText.argb())
                v.setViewPadding(R.id.w_tail, 0, 0, 0, 0)
            }
            sn != null -> {
                kicker = T.snoozedLabel
                v.setImageViewResource(R.id.w_icon, R.drawable.ic_w_alarm)
                v.setInt(R.id.w_icon, "setColorFilter", p.amberText.argb())
                v.setViewVisibility(R.id.w_alarm, View.VISIBLE)
                v.setTextViewText(R.id.w_alarm, Fmt.hm(sn.at))
                v.setTextColor(R.id.w_alarm, textMain)
                v.setTextViewText(R.id.w_tail, sep + T.wSnoozed)
                v.setTextColor(R.id.w_tail, if (onWall) textSub else p.amberText.argb())
                v.setViewPadding(R.id.w_tail, 0, 0, 0, 0)
            }
            next != null -> {
                kicker = T.nextWake
                v.setImageViewResource(R.id.w_icon, R.drawable.ic_w_alarm)
                v.setInt(R.id.w_icon, "setColorFilter", if (onWall) textMain else p.accent.argb())
                v.setViewVisibility(R.id.w_alarm, View.VISIBLE)
                v.setTextViewText(R.id.w_alarm, next.first.timeText)
                v.setTextColor(R.id.w_alarm, textMain)
                // День недели, а не «завтра»: так подпись не устареет в полночь, пока телефон спит.
                val day = next.second.dayOfWeek.getDisplayName(if (big) TextStyle.FULL else TextStyle.SHORT, T.locale)
                val label = next.first.label.takeIf { big && it.isNotBlank() }?.let { " · $it" } ?: ""
                v.setTextViewText(R.id.w_tail, sep + day + label)
                v.setTextColor(R.id.w_tail, textSub)
                v.setViewPadding(R.id.w_tail, 0, 0, 0, 0)
            }
            else -> {
                kicker = T.nextWake
                v.setImageViewResource(R.id.w_icon, R.drawable.ic_w_alarm)
                v.setInt(R.id.w_icon, "setColorFilter", if (onWall) textSub else p.muted.argb())
                v.setViewVisibility(R.id.w_alarm, View.GONE)
                v.setTextViewText(R.id.w_tail, T.alarmsOff)
                v.setTextColor(R.id.w_tail, if (onWall) textSub else p.text3.argb())
                v.setViewPadding(R.id.w_tail, if (big) 0 else gap, 0, 0, 0)
            }
        }
        if (big) {
            v.setTextViewText(R.id.w_kicker, kicker.uppercase(T.locale))
            v.setTextColor(R.id.w_kicker, p.text2.argb())
        }
        if (style == "rect") {
            v.setTextViewText(R.id.w_place, Places.shortName(s))
            v.setTextColor(R.id.w_place, p.text3.argb())
        }

        val open = openApp(ctx)
        v.setOnClickPendingIntent(R.id.w_root, open)
        v.setOnClickPendingIntent(R.id.w_status, if (s.stateId > 0) refreshIntent(ctx) else open)
        return v
    }
}
