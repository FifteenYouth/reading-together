package com.readingtogether.reader.ui.theme

import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme as darkMaterialColors
import androidx.compose.material3.lightColorScheme as lightMaterialColors
import androidx.compose.runtime.remember
import ui.feice.mochi.theme.darkColorScheme as darkMochiColors
import ui.feice.mochi.theme.lightColorScheme as lightMochiColors
import ui.feice.mochi.theme.MochiHostTheme
import ui.feice.mochi.theme.defaultShapes
import ui.feice.mochi.theme.defaultTextStyles
import ui.feice.mochi.theme.MochiMaterials
import ui.feice.mochi.theme.MochiGlass
import ui.feice.mochi.theme.MochiGlassStyle
import ui.feice.mochi.theme.MochiShadows
import ui.feice.mochi.theme.MochiScrollEdge
import ui.feice.mochi.theme.MochiTopBarStyle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.readingtogether.reader.R
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint

/**
 * Verso iOS 仿生无衬线 UI 字体（内置 Noto Sans SC Regular / Medium / Bold）：
 * 字面舒展、重心居中、收口利落，高度还原 PingFang SC / SF Pro 现代阅读质感。
 */
val VresoSans = FontFamily(
    Font(R.font.vreso_sans_regular, FontWeight.Normal),
    Font(R.font.vreso_sans_medium, FontWeight.Medium),
    Font(R.font.vreso_sans_medium, FontWeight.SemiBold),
    Font(R.font.vreso_sans_bold, FontWeight.Bold)
)

/**
 * Verso 的原生无衬线编辑字阶。正文阅读字体由读者另行设置。
 * 窄屏标题克制，信息层级靠字重、间距和行高，而不是每个控件都变大。
 */
object VresoType {
    val largeTitle = 28.sp
    val title1 = 22.sp
    val title2 = 20.sp
    val title3 = 17.sp
    val headline = 15.sp
    val body = 14.sp
    val callout = 13.sp
    val subhead = 12.sp
    val caption = 11.sp
}

private fun editorialType(size: Float, line: Float, weight: FontWeight, tracking: Float = 0f) =
    TextStyle(fontFamily = VresoSans, fontWeight = weight, fontSize = size.sp,
        lineHeight = line.sp, letterSpacing = tracking.sp)

val VresoMaterialTypography = Typography(
    displayLarge = editorialType(28f, 34f, FontWeight.Bold, -.45f),
    displayMedium = editorialType(26f, 32f, FontWeight.Medium, -.4f),
    displaySmall = editorialType(24f, 30f, FontWeight.SemiBold, -.3f),
    headlineLarge = editorialType(26f, 32f, FontWeight.Medium, -.4f),
    headlineMedium = editorialType(22f, 28f, FontWeight.SemiBold, -.25f),
    headlineSmall = editorialType(19f, 24f, FontWeight.Medium, -.15f),
    titleLarge = editorialType(18f, 24f, FontWeight.SemiBold, -.14f),
    titleMedium = editorialType(16f, 21f, FontWeight.SemiBold, -.08f),
    titleSmall = editorialType(15f, 20f, FontWeight.Medium),
    bodyLarge = editorialType(15f, 21f, FontWeight.Normal),
    bodyMedium = editorialType(13.5f, 19f, FontWeight.Normal),
    bodySmall = editorialType(12f, 17f, FontWeight.Normal, .04f),
    labelLarge = editorialType(13.5f, 18f, FontWeight.Medium),
    labelMedium = editorialType(12f, 16f, FontWeight.Medium, .08f),
    labelSmall = editorialType(11f, 15f, FontWeight.Normal, .10f)
)

/** Supply the same scale to real Mochi controls, not only Material text. */
private val VresoMochiTypography = defaultTextStyles().copy(
    displayLarge = VresoMaterialTypography.displayLarge,
    displayMedium = VresoMaterialTypography.displayMedium,
    displaySmall = VresoMaterialTypography.displaySmall,
    headlineLarge = VresoMaterialTypography.headlineLarge,
    headlineMedium = VresoMaterialTypography.headlineMedium,
    headlineSmall = VresoMaterialTypography.headlineSmall,
    titleLarge = VresoMaterialTypography.titleLarge,
    titleMedium = VresoMaterialTypography.titleMedium,
    titleSmall = VresoMaterialTypography.titleSmall,
    bodyLarge = VresoMaterialTypography.bodyLarge,
    bodyMedium = VresoMaterialTypography.bodyMedium,
    bodySmall = VresoMaterialTypography.bodySmall,
    labelLarge = VresoMaterialTypography.labelLarge,
    labelMedium = VresoMaterialTypography.labelMedium,
    labelSmall = VresoMaterialTypography.labelSmall,
    largeTitle = editorialType(28f, 34f, FontWeight.Bold, -.45f),
    navTitle = editorialType(16f, 22f, FontWeight.SemiBold, -.1f),
    body = editorialType(14.5f, 20f, FontWeight.Normal),
    subhead = editorialType(13f, 18f, FontWeight.Normal),
    footnote = editorialType(12.5f, 17f, FontWeight.Medium)
)

/**
 * 现代主义矿物强调色标（保留兼容旧 key：maple / lamp / pine / cyan / dusk / rouge）
 */
enum class AccentLamp(
    val key: String,
    val label: String,
    val lightColor: Color,
    val darkColor: Color
) {
    MAPLE("maple", "国际橙", Color(0xFFD63E26), Color(0xFFF05A40)),
    CYAN("cyan", "克莱因蓝", Color(0xFF1E4DD8), Color(0xFF5B87FF)),
    PINE("pine", "铬绿", Color(0xFF1E6B52), Color(0xFF4EB892)),
    LAMP("lamp", "镉黄", Color(0xFFB88214), Color(0xFFE5B54A)),
    DUSK("dusk", "钴紫", Color(0xFF5540A8), Color(0xFF927EE8)),
    ROUGE("rouge", "氧化铁", Color(0xFF9E344B), Color(0xFFD9687F));

    fun color(isDark: Boolean): Color = if (isDark) darkColor else lightColor

    companion object {
        fun fromKey(key: String?): AccentLamp = entries.firstOrNull { it.key == key } ?: MAPLE
    }
}

@Immutable
data class DengyeColors(
    val isDark: Boolean,
    val bg: Color,
    val bgSolid: Color,
    val glass: Color,
    val glassStrong: Color,
    val glassPill: Color,
    val glassActive: Color,
    val glassBorder: Color,
    val glassHighlight: Color,
    val text: Color,
    val text2: Color,
    val text3: Color,
    val divider: Color,
    val track: Color,
    val chipBg: Color,
    val scrim: Color,
    val accent: Color,
    val accentSoft: Color,
    val accentGlow: Color,
    val friend: Color,
    val friendSoft: Color,
    val friendText: Color,
    val orb1: Color,
    val orb2: Color,
    val orb3: Color
)

fun buildDengyeColors(isDark: Boolean, accentLamp: AccentLamp): DengyeColors {
    val accent = accentLamp.color(isDark)
    return if (isDark) {
        DengyeColors(
            isDark = true,
            bg = Color(0xFF141517),
            bgSolid = Color(0xFF202123),
            glass = Color(0x58171A21),
            glassStrong = Color(0x8A13161C),
            glassPill = Color(0x46191C24),
            glassActive = Color(0x2CFFFFFF),
            glassBorder = Color(0x30F2F1EC),
            glassHighlight = Color(0x42FFFFFF),
            text = Color(0xFFF2F1EC),
            text2 = Color(0xFFC8C6BF),
            text3 = Color(0xFFAFADA7),
            divider = Color(0x1EF2F1EC),
            track = Color(0x22F2F1EC),
            chipBg = Color(0x16F2F1EC),
            scrim = Color(0x6E000000),
            accent = accent,
            accentSoft = accent.copy(alpha = 0.20f),
            accentGlow = accent.copy(alpha = 0.42f),
            friend = Color(0xFF6B93FF),
            friendSoft = Color(0x2A6B93FF),
            friendText = Color(0xFF8FB0FF),
            orb1 = accent.copy(alpha = 0.18f),
            orb2 = Color(0x224D74D6),
            orb3 = Color(0x18A8ACB8)
        )
    } else {
        DengyeColors(
            isDark = false,
            bg = Color(0xFFF2EFE7),
            bgSolid = Color(0xFFFBF9F3),
            glass = Color(0x78FFFCF5),
            glassStrong = Color(0xA6FAF8F2),
            glassPill = Color(0x66FFFDF7),
            glassActive = Color(0xC2FFFDF7),
            glassBorder = Color(0x1E111214),
            glassHighlight = Color(0xF5FFFFFA),
            text = Color(0xFF282723),
            text2 = Color(0xFF5F5C55),
            text3 = Color(0xFF706B61),
            divider = Color(0x2321201D),
            track = Color(0x16111214),
            chipBg = Color(0x0C111214),
            scrim = Color(0x440A0B0D),
            accent = accent,
            accentSoft = accent.copy(alpha = 0.13f),
            accentGlow = accent.copy(alpha = 0.30f),
            friend = Color(0xFF1E4DD8),
            friendSoft = Color(0x1C1E4DD8),
            friendText = Color(0xFF183FB3),
            orb1 = accent.copy(alpha = 0.14f),
            orb2 = Color(0x1C3B62B8),
            orb3 = Color(0x148B8E96)
        )
    }
}

/**
 * 全局液态玻璃圆角规范（杜绝生硬直角方块）
 */
object DengyeRadius {
    val card = 18.dp
    val innerCard = 12.dp
    val sheet = 28.dp
    val control = 14.dp
    val cover = 10.dp
}

fun dengyeGlassHazeStyle(colors: DengyeColors, strong: Boolean = false): HazeStyle = HazeStyle(
    backgroundColor = Color.Transparent,
    tint = HazeTint(if (strong) colors.glassStrong else colors.glassPill),
    blurRadius = if (strong) 26.dp else 20.dp,
    noiseFactor = 0.012f
)

val LocalDengyeColors = staticCompositionLocalOf {
    buildDengyeColors(isDark = false, accentLamp = AccentLamp.MAPLE)
}

/**
 * 提供给全应用任意层级头像组件使用的云端基址与 Token
 */
data class DengyeAvatarAuth(
    val serverBaseUrl: String = "",
    val authToken: String = "",
    val accountId: String = ""
)

val LocalDengyeAvatarAuth = staticCompositionLocalOf { DengyeAvatarAuth() }

@Composable
fun DengyeTheme(
    isDark: Boolean,
    accentLamp: AccentLamp,
    content: @Composable () -> Unit
) {
    val colors = remember(isDark, accentLamp) { buildDengyeColors(isDark, accentLamp) }
    val mochi = remember(colors) {
        val base = if (isDark) darkMochiColors(keyColor = colors.accent) else lightMochiColors(keyColor = colors.accent)
        // Match the paper/ink roles across actual Mochi search, buttons, list
        // groups and menus. Only selected/accent affordances inherit the lamp hue.
        val low = if (isDark) Color(0xFF252628) else Color(0xFFF9F6EE)
        val grouped = if (isDark) Color(0xFF2B2C2E) else Color(0xFFEDE8DE)
        base.copy(primary = colors.accent, onPrimary = Color.White,
            background = colors.bg, onBackground = colors.text,
            surface = colors.bgSolid, onSurface = colors.text,
            onSurfaceVariant = colors.text2, surfaceVariant = grouped,
            surfaceTint = Color.Transparent, outline = colors.text3, outlineVariant = colors.divider,
            surfaceContainerLowest = colors.bgSolid, surfaceContainerLow = low,
            surfaceContainer = grouped, surfaceContainerHigh = low,
            surfaceContainerHighest = if (isDark) Color(0xFF343537) else Color(0xFFE6DFD3),
            surfaceBright = low, surfaceDim = colors.bg)
    }
    val palette = remember(colors) {
        val base = if (isDark) darkMaterialColors() else lightMaterialColors()
        base.copy(primary = colors.accent, secondary = colors.text2,
            background = colors.bg, onBackground = colors.text,
            surface = colors.bgSolid, onSurface = colors.text, onSurfaceVariant = colors.text2,
            surfaceContainer = colors.bgSolid, surfaceContainerHigh = colors.bgSolid,
            outlineVariant = colors.divider, surfaceTint = Color.Transparent)
    }
    // MainActivity owns the window, insets, refresh rate and system bars. The
    // library's host theme retains its real materials/shaders without starting
    // the optional HardwareRenderer/ImageReader warm-up on the reader's first frame.
    MochiHostTheme(colors = mochi, textStyles = VresoMochiTypography, shapes = defaultShapes(),
        materials = remember(colors) {
            val fallback = if (colors.isDark) Color(0xFF292A2D) else Color(0xFFFAF7EF)
            val bar = MochiGlass(adaptive = false, tint = colors.bgSolid.copy(alpha = .035f), fallback = fallback)
            val menu = MochiGlass(style = MochiGlassStyle.Thick, adaptive = false,
                tint = colors.bgSolid.copy(alpha = .12f), fallback = colors.bgSolid)
            val sheet = MochiGlass(style = MochiGlassStyle.Frosted, adaptive = false,
                tint = colors.bgSolid.copy(alpha = .07f), fallback = fallback)
            MochiMaterials(bar = bar, control = bar, menu = menu, alert = menu, sheet = sheet,
                scrollEdge = MochiScrollEdge.of(MochiTopBarStyle.GradientBlur))
        },
        // Restore elevation only for actual popovers/menus. Ordinary paper cards
        // and reader controls keep their own deliberately quiet visual depth.
        shadows = remember { val defaults = MochiShadows(); MochiShadows.None.copy(rest = defaults.rest, floating = defaults.floating) },
        textStyle = TextStyle(fontFamily = VresoSans, letterSpacing = 0.sp)) {
        MaterialTheme(colorScheme = palette, typography = VresoMaterialTypography) {
            CompositionLocalProvider(LocalDengyeColors provides colors,
                LocalTextStyle provides TextStyle(fontFamily = VresoSans, letterSpacing = 0.sp), content = content)
        }
    }
}
