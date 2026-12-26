package com.readingtogether.reader.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import ui.feice.mochi.basic.MochiItem
import ui.feice.mochi.theme.MochiGlass
import ui.feice.mochi.theme.MochiGlassStyle
import ui.feice.mochi.theme.MochiTheme
import kotlin.math.ceil

/** Shared optical menu recipe. A lightly tinted real Thick material keeps its
 * iOS-style refraction and readable ink rather than covering it with a heavy
 * opaque coloured wash. Only unsupported graphics use the distinct matte skin. */
internal data class VresoDropdownAppearance(val glass: MochiGlass, val fallback: Color)

internal fun vresoDropdownAppearance(surface: Color, ink: Color, dark: Boolean): VresoDropdownAppearance {
    val opaque = surface.copy(alpha = 1f)
    val fallback = lerp(opaque, ink.copy(alpha = 1f), if (dark) .115f else .055f)
    return VresoDropdownAppearance(
        glass = MochiGlass(style = MochiGlassStyle.Thick, adaptive = false,
            tint = opaque.copy(alpha = if (dark) .07f else .045f), fallback = fallback),
        fallback = fallback
    )
}

/** Measure the actual menu font, not the page width or a full-width label row.
 * Mochi 0.7.0's native liquid rows reserve 28dp on both sides, 15dp for the
 * check column, and 36dp for a leading icon. A 4dp buffer avoids rounding cuts.
 * Large accessibility fonts may grow modestly beyond the normal compact cap. */
@Composable
internal fun vresoDropdownWidth(items: List<MochiItem>, selectedIndex: Int = -1, minimum: Dp = 160.dp): Dp {
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer()
    val style = MochiTheme.textStyles.bodyLarge
    val labels = items.map { it.label }
    val checks = selectedIndex >= 0 || items.any { it.checked }
    val icons = items.any { it.icon != null }
    val submenu = items.any { it.submenu != null || it.panel != null }
    return remember(measurer, density, style, labels, checks, icons, submenu, minimum) {
        val longest = labels.maxOfOrNull { label ->
            with(density) {
                measurer.measure(AnnotatedString(label), style = style,
                    maxLines = 1, softWrap = false).size.width.toDp().value
            }
        } ?: 0f
        val reserved = 60f + (if (checks) 15f else 0f) +
            (if (icons) 36f else 0f) + (if (submenu) 22f else 0f)
        val maxWidth = if (density.fontScale > 1.3f) 244.dp else 208.dp
        (ceil((longest + reserved) / 8f) * 8f).dp.coerceIn(minimum.coerceAtMost(maxWidth), maxWidth)
    }
}
