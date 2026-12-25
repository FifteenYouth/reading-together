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
            bg = Color(0xFF0A0B0D),
            bgSolid = Color(0xFF121418),
            glass = Color(0x5215171D),
            glassStrong = Color(0x7A12141A),
            glassPill = Color(0x3E14161C),
            glassActive = Color(0x26FFFFFF),
            glassBorder = Color(0x2CF2F1EC),
            glassHighlight = Color(0x38FFFFFF),
            text = Color(0xFFF2F1EC),
            text2 = Color(0xC2F2F1EC),
            text3 = Color(0x86F2F1EC),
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
            bg = Color(0xFFF4F4F1),
            bgSolid = Color(0xFFFAFAF8),
            glass = Color(0x66FFFFFF),
            glassStrong = Color(0x88FAFAF8),
            glassPill = Color(0x4CFFFFFF),
            glassActive = Color(0x96FFFFFF),
            glassBorder = Color(0x28111214),
            glassHighlight = Color(0xEBFFFFFF),
            text = Color(0xFF111214),
            text2 = Color(0xBA111214),
            text3 = Color(0x82111214),
            divider = Color(0x18111214),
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
 * Haze 1.5.2 建筑级超通透毛玻璃：
 * - 极低雾度与透明底色，锐利放行底部几何书封与中性光线
 */
fun dengyeGlassHazeStyle(colors: DengyeColors, strong: Boolean = false): HazeStyle = HazeStyle(
    backgroundColor = Color.Transparent,
    tint = HazeTint(if (strong) colors.glassStrong else colors.glassPill),
    blurRadius = if (strong) 22.dp else 16.dp,
    noiseFactor = 0.015f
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
