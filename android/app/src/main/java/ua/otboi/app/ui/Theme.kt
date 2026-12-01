package ua.otboi.app.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import ua.otboi.app.R
import ua.otboi.app.data.Store

/** Набор цветов одной темы. */
data class Palette(
    val id: String,
    val light: Boolean,
    val bg: Long, val surface: Long, val surface2: Long, val sheet: Long,
    val stroke: Long, val strokeDim: Long, val strokeOff: Long, val chip: Long,
    val text: Long, val text2: Long, val text3: Long, val muted: Long, val track: Long,
    val accent: Long, val accentDeep: Long, val accentLight: Long, val accentPale: Long, val onAccent: Long,
    val hero: Long, val ghost: Long, val dim: Long,
    val mint: Long, val mintText: Long, val mintBg: Long,
    val red: Long, val redText: Long, val redBg: Long, val redBorder: Long,
    val amber: Long, val amberText: Long, val amberBg: Long,
    val grey: Long, val nav: Long, val navStroke: Long,
)

object Palettes {
    val night = Palette(
        id = "night", light = false,
        bg = 0xFF000000, surface = 0xFF0E0B14, surface2 = 0xFF140D22, sheet = 0xFF0B0812,
        stroke = 0xFF2E1F4D, strokeDim = 0xFF1E1830, strokeOff = 0xFF16121F, chip = 0xFF3B2A5C,
        text = 0xFFF3EEFF, text2 = 0xFFB3A8CC, text3 = 0xFF8E84A8, muted = 0xFF5E5675, track = 0xFF1E1830,
        accent = 0xFFA855F7, accentDeep = 0xFF2A1650, accentLight = 0xFFC9A0FF, accentPale = 0xFFE2CCFF, onAccent = 0xFFFFFFFF,
        hero = 0xFFFFFFFF, ghost = 0xFF2A2438, dim = 0xFF4A4260,
        mint = 0xFF5EEAD4, mintText = 0xFF9EF0D6, mintBg = 0xFF0F1F1B,
        red = 0xFFFF4D6D, redText = 0xFFFF9EB0, redBg = 0xFF2A0D16, redBorder = 0xFF4A1726,
        amber = 0xFFFFB547, amberText = 0xFFFFD08A, amberBg = 0xFF261A07,
        grey = 0xFF16121F, nav = 0xFF07050C, navStroke = 0xFF1A1426,
    )
    val ocean = Palette(
        id = "ocean", light = false,
        bg = 0xFF03101A, surface = 0xFF0A1A26, surface2 = 0xFF0E2232, sheet = 0xFF071520,
        stroke = 0xFF1C3B53, strokeDim = 0xFF132B3D, strokeOff = 0xFF0F2232, chip = 0xFF24475F,
        text = 0xFFE8F4FB, text2 = 0xFFA6C3D4, text3 = 0xFF7C9AAD, muted = 0xFF4C687A, track = 0xFF132B3D,
        accent = 0xFF22B8CF, accentDeep = 0xFF0E3442, accentLight = 0xFF7DD8E8, accentPale = 0xFFBDEEF6, onAccent = 0xFF032229,
        hero = 0xFFFFFFFF, ghost = 0xFF15304A, dim = 0xFF3E5B70,
        mint = 0xFF4ADE80, mintText = 0xFFA7F3C0, mintBg = 0xFF0B2418,
        red = 0xFFFF5C7A, redText = 0xFFFFA3B5, redBg = 0xFF2A0F1C, redBorder = 0xFF4A1A2C,
        amber = 0xFFFFB547, amberText = 0xFFFFD08A, amberBg = 0xFF2A1D0A,
        grey = 0xFF0F2232, nav = 0xFF020B12, navStroke = 0xFF10263A,
    )
    val emerald = Palette(
        id = "emerald", light = false,
        bg = 0xFF040907, surface = 0xFF0A1712, surface2 = 0xFF0C241B, sheet = 0xFF07110E,
        stroke = 0xFF184837, strokeDim = 0xFF132D23, strokeOff = 0xFF0F1F19, chip = 0xFF205F48,
        text = 0xFFEDFCF7, text2 = 0xFFACC8BE, text3 = 0xFF88A59A, muted = 0xFF597369, track = 0xFF132D23,
        accent = 0xFF34D399, accentDeep = 0xFF0F3527, accentLight = 0xFF71E0B8, accentPale = 0xFFB8F0DB, onAccent = 0xFF071D15,
        hero = 0xFFFFFFFF, ghost = 0xFF18382C, dim = 0xFF455E55,
        mint = 0xFF5EEAD4, mintText = 0xFF9EF0D6, mintBg = 0xFF0F1F1B,
        red = 0xFFFF4D6D, redText = 0xFFFF9EB0, redBg = 0xFF2A0D16, redBorder = 0xFF4A1726,
        amber = 0xFFFFB547, amberText = 0xFFFFD08A, amberBg = 0xFF261A07,
        grey = 0xFF0F1F19, nav = 0xFF020504, navStroke = 0xFF0F241C,
    )
    val ember = Palette(
        id = "ember", light = false,
        bg = 0xFF090504, surface = 0xFF170D0A, surface2 = 0xFF24130C, sheet = 0xFF110A07,
        stroke = 0xFF482518, strokeDim = 0xFF2D1A13, strokeOff = 0xFF1F130F, chip = 0xFF5F3120,
        text = 0xFFFCF1ED, text2 = 0xFFC8B4AC, text3 = 0xFFA59088, muted = 0xFF736059, track = 0xFF2D1A13,
        accent = 0xFFFF7A45, accentDeep = 0xFF3F1F12, accentLight = 0xFFFFA27D, accentPale = 0xFFFFD0BE, onAccent = 0xFF1D0D07,
        hero = 0xFFFFFFFF, ghost = 0xFF382018, dim = 0xFF5E4C45,
        mint = 0xFF5EEAD4, mintText = 0xFF9EF0D6, mintBg = 0xFF0F1F1B,
        red = 0xFFFF4D6D, redText = 0xFFFF9EB0, redBg = 0xFF2A0D16, redBorder = 0xFF4A1726,
        amber = 0xFFFFB547, amberText = 0xFFFFD08A, amberBg = 0xFF261A07,
        grey = 0xFF1F130F, nav = 0xFF050302, navStroke = 0xFF24150F,
    )
    val sakura = Palette(
        id = "sakura", light = false,
        bg = 0xFF090406, surface = 0xFF170A10, surface2 = 0xFF230D17, sheet = 0xFF11080C,
        stroke = 0xFF471A2F, strokeDim = 0xFF2C141F, strokeOff = 0xFF1F0F16, chip = 0xFF5D223E,
        text = 0xFFFCEEF4, text2 = 0xFFC7ADB9, text3 = 0xFFA48996, muted = 0xFF725A65, track = 0xFF2C141F,
        accent = 0xFFF472B6, accentDeep = 0xFF3D1C2D, accentLight = 0xFFF79CCC, accentPale = 0xFFFBCEE5, onAccent = 0xFF1D0711,
        hero = 0xFFFFFFFF, ghost = 0xFF361927, dim = 0xFF5E4651,
        mint = 0xFF5EEAD4, mintText = 0xFF9EF0D6, mintBg = 0xFF0F1F1B,
        red = 0xFFFF4D6D, redText = 0xFFFF9EB0, redBg = 0xFF2A0D16, redBorder = 0xFF4A1726,
        amber = 0xFFFFB547, amberText = 0xFFFFD08A, amberBg = 0xFF261A07,
        grey = 0xFF1F0F16, nav = 0xFF050203, navStroke = 0xFF231019,
    )
    val midnight = Palette(
        id = "midnight", light = false,
        bg = 0xFF03040A, surface = 0xFF090C18, surface2 = 0xFF0B0F26, sheet = 0xFF070912,
        stroke = 0xFF161F4B, strokeDim = 0xFF12162E, strokeOff = 0xFF0E1120, chip = 0xFF1D2863,
        text = 0xFFEDEFFD, text2 = 0xFFABB0CA, text3 = 0xFF878CA6, muted = 0xFF585C74, track = 0xFF12162E,
        accent = 0xFF7C8CFF, accentDeep = 0xFF1E2240, accentLight = 0xFFA3AEFF, accentPale = 0xFFD1D7FF, onAccent = 0xFF070B1D,
        hero = 0xFFFFFFFF, ghost = 0xFF161C39, dim = 0xFF434860,
        mint = 0xFF5EEAD4, mintText = 0xFF9EF0D6, mintBg = 0xFF0F1F1B,
        red = 0xFFFF4D6D, redText = 0xFFFF9EB0, redBg = 0xFF2A0D16, redBorder = 0xFF4A1726,
        amber = 0xFFFFB547, amberText = 0xFFFFD08A, amberBg = 0xFF261A07,
        grey = 0xFF0E1120, nav = 0xFF020205, navStroke = 0xFF0E1225,
    )
    val gold = Palette(
        id = "gold", light = false,
        bg = 0xFF090704, surface = 0xFF17130A, surface2 = 0xFF241C0C, sheet = 0xFF110E07,
        stroke = 0xFF483818, strokeDim = 0xFF2D2413, strokeOff = 0xFF1F1A0F, chip = 0xFF5F4A20,
        text = 0xFFFCF7ED, text2 = 0xFFC8BFAC, text3 = 0xFFA59B88, muted = 0xFF736A59, track = 0xFF2D2413,
        accent = 0xFFF5B83D, accentDeep = 0xFF3D2E11, accentLight = 0xFFF8CD77, accentPale = 0xFFFCE6BB, onAccent = 0xFF1D1507,
        hero = 0xFFFFFFFF, ghost = 0xFF382D18, dim = 0xFF5E5645,
        mint = 0xFF5EEAD4, mintText = 0xFF9EF0D6, mintBg = 0xFF0F1F1B,
        red = 0xFFFF4D6D, redText = 0xFFFF9EB0, redBg = 0xFF2A0D16, redBorder = 0xFF4A1726,
        amber = 0xFFFFB547, amberText = 0xFFFFD08A, amberBg = 0xFF261A07,
        grey = 0xFF1F1A0F, nav = 0xFF050402, navStroke = 0xFF241D0F,
    )
    val mono = Palette(
        id = "mono", light = false,
        bg = 0xFF000000, surface = 0xFF111111, surface2 = 0xFF181818, sheet = 0xFF0C0C0C,
        stroke = 0xFF303030, strokeDim = 0xFF202020, strokeOff = 0xFF171717, chip = 0xFF404040,
        text = 0xFFF5F5F5, text2 = 0xFFBABABA, text3 = 0xFF969696, muted = 0xFF666666, track = 0xFF202020,
        accent = 0xFFE6E6EA, accentDeep = 0xFF333333, accentLight = 0xFFEEEEF0, accentPale = 0xFFF6F6F8, onAccent = 0xFF121212,
        hero = 0xFFFFFFFF, ghost = 0xFF282828, dim = 0xFF525252,
        mint = 0xFF5EEAD4, mintText = 0xFF9EF0D6, mintBg = 0xFF0F1F1B,
        red = 0xFFFF4D6D, redText = 0xFFFF9EB0, redBg = 0xFF2A0D16, redBorder = 0xFF4A1726,
        amber = 0xFFFFB547, amberText = 0xFFFFD08A, amberBg = 0xFF261A07,
        grey = 0xFF171717, nav = 0xFF050506, navStroke = 0xFF1A1A1A,
    )
    /** Только тёмные темы. «Графит» и «Светлая» убраны в 1.4.1 — их настройка переносится на «Ночь». */
    val all = listOf(night, ocean, midnight, emerald, ember, sakura, gold, mono)
    fun byId(id: String): Palette = all.firstOrNull { it.id == id } ?: night
}

/**
 * Текущая тема. Это состояние Compose: все, кто читает цвета из C, перерисуются при смене темы.
 * При запуске выставляется из настроек в OtboiApp, чтобы не было мигания.
 */
object Th {
    var p: Palette by mutableStateOf(Palettes.night)
}

/** Цвета текущей темы. */
object C {
    val Bg get() = Color(Th.p.bg)
    val Surface get() = Color(Th.p.surface)
    val Surface2 get() = Color(Th.p.surface2)
    val Sheet get() = Color(Th.p.sheet)
    val Stroke get() = Color(Th.p.stroke)
    val StrokeDim get() = Color(Th.p.strokeDim)
    val StrokeOff get() = Color(Th.p.strokeOff)
    val Chip get() = Color(Th.p.chip)
    val Text get() = Color(Th.p.text)
    val Text2 get() = Color(Th.p.text2)
    val Text3 get() = Color(Th.p.text3)
    val Muted get() = Color(Th.p.muted)
    val Track get() = Color(Th.p.track)
    val Accent get() = Color(Th.p.accent)
    val OnAccent get() = Color(Th.p.onAccent)
    val PurpleDeep get() = Color(Th.p.accentDeep)
    val PurpleLight get() = Color(Th.p.accentLight)
    val PurplePale get() = Color(Th.p.accentPale)
    val Hero get() = Color(Th.p.hero)
    val Ghost get() = Color(Th.p.ghost)
    val Dim get() = Color(Th.p.dim)
    val Mint get() = Color(Th.p.mint)
    val MintText get() = Color(Th.p.mintText)
    val MintBg get() = Color(Th.p.mintBg)
    val Red get() = Color(Th.p.red)
    val RedText get() = Color(Th.p.redText)
    val RedBg get() = Color(Th.p.redBg)
    val RedBorder get() = Color(Th.p.redBorder)
    val Amber get() = Color(Th.p.amber)
    val AmberText get() = Color(Th.p.amberText)
    val AmberBg get() = Color(Th.p.amberBg)
    val Grey get() = Color(Th.p.grey)
    val Nav get() = Color(Th.p.nav)
    val NavStroke get() = Color(Th.p.navStroke)
}

val Onest = FontFamily(
    Font(R.font.onest_regular, FontWeight.Normal),
    Font(R.font.onest_medium, FontWeight.Medium),
    Font(R.font.onest_semibold, FontWeight.SemiBold),
    Font(R.font.onest_bold, FontWeight.Bold),
)

/** Стиль «красивых цифр» — выбирается в «Ещё». */
enum class DigitStyle(
    val id: String,
    val hero: FontFamily,
    val heroWeight: FontWeight,
    val heroSize: Float,
    val heroSpacing: Float,
    val small: FontFamily,
    val smallWeight: FontWeight,
    val smallScale: Float,
) {
    ELEGANT(
        "elegant",
        FontFamily(Font(R.font.bodoni_text, FontWeight.SemiBold)), FontWeight.SemiBold, 108f, -1f,
        FontFamily(Font(R.font.bodoni_text, FontWeight.SemiBold)), FontWeight.SemiBold, 1f,
    ),
    THIN(
        "thin",
        FontFamily(Font(R.font.outfit_thin, FontWeight.Thin)), FontWeight.Thin, 116f, -4f,
        FontFamily(Font(R.font.outfit_light, FontWeight.Light)), FontWeight.Light, 1f,
    ),
    BOLD(
        "bold",
        FontFamily(Font(R.font.bebas_neue, FontWeight.Normal)), FontWeight.Normal, 136f, 2f,
        FontFamily(Font(R.font.bebas_neue, FontWeight.Normal)), FontWeight.Normal, 1.2f,
    );

    companion object {
        fun from(id: String): DigitStyle = entries.firstOrNull { it.id == id } ?: ELEGANT
    }
}

val LocalAccent = staticCompositionLocalOf { Color(0xFFA855F7) }
val LocalDigits = staticCompositionLocalOf { DigitStyle.ELEGANT }

@Composable
fun OtboiTheme(content: @Composable () -> Unit) {
    val s by Store.settings.collectAsState()
    val p = Palettes.byId(s.themeId)
    LaunchedEffect(p.id) { if (Th.p.id != p.id) Th.p = p }
    val digits = DigitStyle.from(s.digitStyle)
    val accent = Color(p.accent)
    val scheme = if (p.light) {
        lightColorScheme(
            primary = accent, onPrimary = Color(p.onAccent), secondary = accent,
            background = Color(p.bg), onBackground = Color(p.text),
            surface = Color(p.sheet), onSurface = Color(p.text),
            surfaceVariant = Color(p.surface), onSurfaceVariant = Color(p.text2), outline = Color(p.stroke),
        )
    } else {
        darkColorScheme(
            primary = accent, onPrimary = Color(p.onAccent), secondary = accent,
            background = Color(p.bg), onBackground = Color(p.text),
            surface = Color(p.sheet), onSurface = Color(p.text),
            surfaceVariant = Color(p.surface), onSurfaceVariant = Color(p.text2), outline = Color(p.stroke),
        )
    }
    MaterialTheme(colorScheme = scheme) {
        CompositionLocalProvider(LocalAccent provides accent, LocalDigits provides digits) {
            content()
        }
    }
}
