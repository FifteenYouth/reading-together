package com.readingtogether.reader.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint

/**
 * 6 色灯火代表色（对齐 reader-prototype.html）
 */
enum class AccentLamp(
    val key: String,
    val label: String,
    val lightColor: Color,
    val darkColor: Color
) {
    MAPLE("maple", "枫红", Color(0xFFC95239), Color(0xFFE0745A)),
    LAMP("lamp", "灯黄", Color(0xFFA97718), Color(0xFFEBBE74)),
    PINE("pine", "松绿", Color(0xFF2F7D63), Color(0xFF79B496)),
    CYAN("cyan", "霁青", Color(0xFF2E6F95), Color(0xFF6DA7C9)),
    DUSK("dusk", "暮紫", Color(0xFF735398), Color(0xFFA88BC4)),
    ROUGE("rouge", "胭脂", Color(0xFFA84A66), Color(0xFFD48096));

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
            bg = Color(0xFF0E1014),
            bgSolid = Color(0xFF151820),
            glass = Color(0x471B1F29),
            glassStrong = Color(0x6E171B24),
            glassPill = Color(0x33161A24),
            glassActive = Color(0x26FFFFFF),
            glassBorder = Color(0x33F2EADA),
            glassHighlight = Color(0x48FFFFFF),
            text = Color(0xFFF3ECE0),
            text2 = Color(0xD1F3ECE0),
            text3 = Color(0xA6F3ECE0),
            divider = Color(0x1FF2EBDC),
            track = Color(0x22F2EBDC),
            chipBg = Color(0x17F2EBDC),
            scrim = Color(0x5A000000),
            accent = accent,
            accentSoft = accent.copy(alpha = 0.24f),
            accentGlow = accent.copy(alpha = 0.48f),
            friend = Color(0xFF79B496),
            friendSoft = Color(0x3279B496),
            friendText = Color(0xFF8FD0AE),
            orb1 = accent.copy(alpha = 0.36f),
            orb2 = Color(0x476DA7C9),
            orb3 = Color(0x38EBBE74)
        )
    } else {
        DengyeColors(
            isDark = false,
            bg = Color(0xFFF3EDE4),
            bgSolid = Color(0xFFFBF8F3),
            glass = Color(0x52FFFFFF),
            glassStrong = Color(0x6EFFFDF9),
            glassPill = Color(0x36FFFFFF),
            glassActive = Color(0x7AFFFFFF),
            glassBorder = Color(0x33FFFFFF),
            glassHighlight = Color(0xF0FFFFFF),
            text = Color(0xFF1D1A16),
            text2 = Color(0xCC1D1A16),
            text3 = Color(0xA31D1A16),
            divider = Color(0x161D1A16),
            track = Color(0x191D1A16),
            chipBg = Color(0x0E1D1A16),
            scrim = Color(0x3614120F),
            accent = accent,
            accentSoft = accent.copy(alpha = 0.16f),
            accentGlow = accent.copy(alpha = 0.36f),
            friend = Color(0xFF2F7D63),
            friendSoft = Color(0x242F7D63),
            friendText = Color(0xFF1E5D48),
            orb1 = accent.copy(alpha = 0.34f),
            orb2 = Color(0x4D6FA591),
            orb3 = Color(0x45D5AE6B)
        )
    }
}

/**
 * Haze 1.5.2 水晶级超通透 Liquid Glass：
 * - backgroundColor 设为透明，彻底放行底部书封与光斑色彩
 * - 16dp 轻盈模糊（悬浮栏）/ 22dp（弹窗），透而不糊、层次通透
 */
fun dengyeGlassHazeStyle(colors: DengyeColors, strong: Boolean = false): HazeStyle = HazeStyle(
    backgroundColor = Color.Transparent,
    tint = HazeTint(if (strong) colors.glassStrong else colors.glassPill),
    blurRadius = if (strong) 22.dp else 16.dp,
    noiseFactor = 0.02f
)

val LocalDengyeColors = staticCompositionLocalOf {
    buildDengyeColors(isDark = false, accentLamp = AccentLamp.MAPLE)
}

@Composable
fun DengyeTheme(
    isDark: Boolean,
    accentLamp: AccentLamp,
    content: @Composable () -> Unit
) {
    val colors = buildDengyeColors(isDark = isDark, accentLamp = accentLamp)
    CompositionLocalProvider(LocalDengyeColors provides colors) {
        content()
    }
}
