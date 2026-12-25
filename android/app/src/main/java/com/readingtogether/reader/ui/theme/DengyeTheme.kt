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
 * Vreso iOS 仿生无衬线 UI 字体（内置 Noto Sans SC Regular / Medium / Bold）：
 * 字面舒展、重心居中、收口利落，高度还原 PingFang SC / SF Pro 现代阅读质感。
 */
val VresoSans = FontFamily(
    Font(R.font.vreso_sans_regular, FontWeight.Normal),
    Font(R.font.vreso_sans_medium, FontWeight.Medium),
    Font(R.font.vreso_sans_medium, FontWeight.SemiBold),
    Font(R.font.vreso_sans_bold, FontWeight.Bold)
)

/**
 * 严格对齐 iOS Human Interface Guidelines (Dynamic Type) 的 9 档字号阶梯
 * 全站 UI 最低字号 11.sp，杜绝碎片化字号与拥挤裁切。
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

val VresoMaterialTypography = Typography(
    displayLarge = TextStyle(fontFamily = VresoSans, fontWeight = FontWeight.Bold, fontSize = 28.sp, lineHeight = 34.sp, letterSpacing = (-0.4).sp),
    headlineMedium = TextStyle(fontFamily = VresoSans, fontWeight = FontWeight.SemiBold, fontSize = 22.sp, lineHeight = 28.sp, letterSpacing = (-0.25).sp),
    titleLarge = TextStyle(fontFamily = VresoSans, fontWeight = FontWeight.SemiBold, fontSize = 20.sp, lineHeight = 26.sp, letterSpacing = (-0.2).sp),
    titleMedium = TextStyle(fontFamily = VresoSans, fontWeight = FontWeight.SemiBold, fontSize = 17.sp, lineHeight = 22.sp, letterSpacing = (-0.1).sp),
    titleSmall = TextStyle(fontFamily = VresoSans, fontWeight = FontWeight.Medium, fontSize = 15.sp, lineHeight = 20.sp),
    bodyLarge = TextStyle(fontFamily = VresoSans, fontWeight = FontWeight.Normal, fontSize = 14.sp, lineHeight = 21.sp),
    bodyMedium = TextStyle(fontFamily = VresoSans, fontWeight = FontWeight.Normal, fontSize = 13.sp, lineHeight = 19.sp),
    labelLarge = TextStyle(fontFamily = VresoSans, fontWeight = FontWeight.Medium, fontSize = 13.sp, lineHeight = 18.sp),
    labelMedium = TextStyle(fontFamily = VresoSans, fontWeight = FontWeight.Medium, fontSize = 12.sp, lineHeight = 16.sp),
    labelSmall = TextStyle(fontFamily = VresoSans, fontWeight = FontWeight.Normal, fontSize = 11.sp, lineHeight = 15.sp)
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
            bg = Color(0xFFF6F5F2),
            bgSolid = Color(0xFFFFFEFC),
            glass = Color(0x78FFFFFF),
            glassStrong = Color(0xA6FAFAF8),
            glassPill = Color(0x66FFFFFF),
            glassActive = Color(0xC2FFFFFF),
            glassBorder = Color(0x1E111214),
            glassHighlight = Color(0xF5FFFFFF),
            text = Color(0xFF202123),
            text2 = Color(0xFF56565A),
            text3 = Color(0xFF67676B),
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
        if (isDark) darkMochiColors(keyColor = colors.accent) else lightMochiColors(keyColor = colors.accent)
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
    MochiHostTheme(colors = mochi, textStyles = defaultTextStyles(), shapes = defaultShapes(),
        materials = remember { MochiMaterials(bar = MochiGlass(adaptive = false)) },
        textStyle = TextStyle(fontFamily = VresoSans, letterSpacing = 0.sp)) {
        MaterialTheme(colorScheme = palette, typography = VresoMaterialTypography) {
            CompositionLocalProvider(LocalDengyeColors provides colors,
                LocalTextStyle provides TextStyle(fontFamily = VresoSans, letterSpacing = 0.sp), content = content)
        }
    }
}
