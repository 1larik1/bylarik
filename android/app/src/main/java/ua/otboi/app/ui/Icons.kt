package ua.otboi.app.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/** Линейные иконки 24×24 (как в макете). */
object Ic {
    private fun circle(cx: Float, cy: Float, r: Float): String =
        "M${cx - r} $cy a$r $r 0 1 0 ${2 * r} 0 a$r $r 0 1 0 ${-2 * r} 0"

    private fun icon(name: String, vararg paths: String, width: Float = 2f): ImageVector {
        val b = ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f)
        for (p in paths) {
            b.addPath(
                pathData = addPathNodes(p),
                fill = null,
                stroke = SolidColor(Color.White),
                strokeLineWidth = width,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
        }
        return b.build()
    }

    val pin by lazy { icon("pin", "M12 21s-7-6.2-7-11.5A7 7 0 0 1 19 9.5C19 14.8 12 21 12 21z", circle(12f, 9.5f, 2.5f)) }
    val clock by lazy { icon("clock", circle(12f, 13f, 8f), "M12 9v4l2 2", "M5 4L2.5 6.5", "M19 4l2.5 2.5") }
    val rss by lazy { icon("rss", "M4 11a9 9 0 0 1 9 9", "M4 4a16 16 0 0 1 16 16", circle(5f, 19f, 1.5f)) }
    val map by lazy { icon("map", "M9 4L3 6v14l6-2 6 2 6-2V4l-6 2-6-2z", "M9 4v14", "M15 6v14") }
    val dots by lazy { icon("dots", circle(5f, 12f, 1.5f), circle(12f, 12f, 1.5f), circle(19f, 12f, 1.5f)) }
    val plus by lazy { icon("plus", "M12 5v14", "M5 12h14", width = 2.4f) }
    val hourglass by lazy {
        icon("hourglass", "M7 3h10", "M7 21h10", "M8 3c0 5 8 5 8 9s-8 4-8 9", "M16 3c0 5-8 5-8 9s8 4 8 9")
    }
    val check by lazy { icon("check", "M5 12.5l4.5 4.5L19 7.5", width = 2.4f) }
    val refresh by lazy { icon("refresh", "M20 12a8 8 0 1 1-2.34-5.66", "M20 4v5h-5") }
    val trash by lazy { icon("trash", "M4 7h16", "M9 7V4h6v3", "M6 7l1 13h10l1-13") }
    val chevron by lazy { icon("chevron", "M9 6l6 6-6 6") }
    val back by lazy { icon("back", "M15 6l-6 6 6 6") }
    val globe by lazy { icon("globe", circle(12f, 12f, 9f), "M3 12h18", "M12 3a14 14 0 0 1 0 18", "M12 3a14 14 0 0 0 0 18") }
    val search by lazy { icon("search", circle(11f, 11f, 7f), "M20 20l-4-4") }
    val bell by lazy { icon("bell", "M6 16v-5a6 6 0 0 1 12 0v5l2 2H4l2-2z", "M10 20a2 2 0 0 0 4 0") }
    val warn by lazy { icon("warn", "M12 3l10 18H2L12 3z", "M12 10v5", "M12 18v0.01") }
    val play by lazy { icon("play", "M8 5.5v13l10.5-6.5z") }
    val stop by lazy { icon("stop", "M7 7h10v10H7z") }
    val music by lazy { icon("music", "M9 18V5l11-2v13", circle(6f, 18f, 3f), circle(17f, 16f, 3f)) }
    val folder by lazy { icon("folder", "M3 7a2 2 0 0 1 2-2h4l2 2h8a2 2 0 0 1 2 2v8a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2z") }
    val vibrate by lazy { icon("vibrate", "M8 4h8v16H8z", "M4 8v8", "M20 8v8") }
    val sun by lazy {
        icon(
            "sun", circle(12f, 12f, 4f), "M12 2v2", "M12 20v2", "M2 12h2", "M20 12h2",
            "M4.9 4.9l1.4 1.4", "M17.7 17.7l1.4 1.4", "M4.9 19.1l1.4-1.4", "M17.7 6.3l1.4-1.4",
        )
    }
    val cloud by lazy { icon("cloud", "M7 18h10a4 4 0 0 0 0-8 6 6 0 0 0-11.5 1.5A3.5 3.5 0 0 0 7 18z") }
    val rain by lazy { icon("rain", "M7 15h10a4 4 0 0 0 0-8 6 6 0 0 0-11.5 1.5A3.5 3.5 0 0 0 7 15z", "M8 18l-1 3", "M12 18l-1 3", "M16 18l-1 3") }
    val snow by lazy { icon("snow", "M7 14h10a4 4 0 0 0 0-8 6 6 0 0 0-11.5 1.5A3.5 3.5 0 0 0 7 14z", "M8 18v0.01", "M12 20v0.01", "M16 18v0.01", "M10 22v0.01", "M14 22v0.01") }
    val storm by lazy { icon("storm", "M7 14h10a4 4 0 0 0 0-8 6 6 0 0 0-11.5 1.5A3.5 3.5 0 0 0 7 14z", "M12 15l-2 4h4l-2 4") }
    val fog by lazy { icon("fog", "M4 9h16", "M6 13h12", "M4 17h16") }
    val speaker by lazy { icon("speaker", "M11 5L6 9H3v6h3l5 4z", "M15.5 8.5a5 5 0 0 1 0 7", "M18.5 5.5a9 9 0 0 1 0 13") }
    val backspace by lazy { icon("backspace", "M21 5H9l-6 7 6 7h12a1 1 0 0 0 1-1V6a1 1 0 0 0-1-1z", "M12 9l6 6M18 9l-6 6") }
    val palette by lazy {
        icon(
            "palette",
            "M12 3a9 9 0 1 0 0 18c1 0 1.6-.7 1.6-1.5 0-.9-.7-1.3-.7-2.1 0-.9.7-1.6 1.6-1.6H17a4 4 0 0 0 4-4c0-4.8-4-8.8-9-8.8z",
            circle(7.5f, 11f, 0.6f), circle(10f, 7f, 0.6f), circle(14.5f, 7f, 0.6f),
        )
    }
    val digits by lazy { icon("digits", "M4 8l3-2v12", "M11 9a2.5 2.5 0 0 1 5 0c0 2.6-5 4.4-5 9h5", "M19 6h2") }
    val widget by lazy { icon("widget", "M4 4h7v7H4z", "M13 4h7v7h-7z", "M4 13h7v7H4z", "M13 13h7v7h-7z") }
    val hand by lazy {
        icon(
            "hand",
            "M8 13V5.5a1.5 1.5 0 0 1 3 0V11",
            "M11 11V4.5a1.5 1.5 0 0 1 3 0V11",
            "M14 11V6a1.5 1.5 0 0 1 3 0v8a6 6 0 0 1-6 6h-.5a5 5 0 0 1-4.1-2.2l-2.6-3.7a1.4 1.4 0 0 1 2.2-1.8L8 14",
        )
    }
    val plane by lazy { icon("plane", "M21 4L3 11l6 2.2L11 20l3.2-4 4.8 4z", "M9 13.2L21 4") }
    val flask by lazy { icon("flask", "M9 3h6", "M10 3v6l-5 8.5A2 2 0 0 0 6.7 21h10.6a2 2 0 0 0 1.7-3.5L14 9V3") }
    val list by lazy { icon("list", "M9 6h11M9 12h11M9 18h11", "M4.5 6h.01M4.5 12h.01M4.5 18h.01") }
    val shield by lazy { icon("shield", "M12 3l8 3v6c0 4.5-3.4 8-8 9-4.6-1-8-4.5-8-9V6z", "M8.5 12l2.5 2.5 4.5-5") }
    val shirt by lazy { icon("shirt", "M8 4l-5 3 2 4 3-1v10h8V10l3 1 2-4-5-3a4 4 0 0 1-8 0z") }

    /** Иконка погоды по коду WMO. */
    fun weather(code: Int): ImageVector = when (code) {
        0, 1 -> sun
        2, 3 -> cloud
        45, 48 -> fog
        71, 73, 75, 77, 85, 86 -> snow
        95, 96, 99 -> storm
        51, 53, 55, 56, 57, 61, 63, 65, 66, 67, 80, 81, 82 -> rain
        else -> cloud
    }
}
