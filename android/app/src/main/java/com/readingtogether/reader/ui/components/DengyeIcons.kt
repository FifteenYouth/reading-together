package com.readingtogether.reader.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * 统一 1.45px 极细线框矢量图标（24x24 网格，对齐 reader-prototype.html）
 */
@Composable
fun DengyeIcon(
    tint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 19.dp,
    strokeWidthDp: Dp = 1.45.dp,
    draw: DrawScope.(scale: Float, stroke: Stroke, color: Color) -> Unit
) {
    Canvas(modifier = modifier.size(size)) {
        val s = this.size.width / 24f
        val stroke = Stroke(
            width = strokeWidthDp.toPx(),
            cap = StrokeCap.Round,
            join = StrokeJoin.Round
        )
        draw(s, stroke, tint)
    }
}

@Composable
fun ShelfIcon(tint: Color, size: Dp = 18.dp, modifier: Modifier = Modifier) {
    DengyeIcon(tint = tint, size = size, modifier = modifier) { s, stroke, c ->
        val p = Path().apply {
            moveTo(6.5f * s, 3f * s)
            lineTo(19f * s, 3f * s)
            lineTo(19f * s, 21f * s)
            lineTo(6.5f * s, 21f * s)
            cubicTo(5f * s, 21f * s, 4f * s, 20f * s, 4f * s, 18.5f * s)
            lineTo(4f * s, 5.5f * s)
            cubicTo(4f * s, 4f * s, 5f * s, 3f * s, 6.5f * s, 3f * s)
            close()
        }
        drawPath(p, c, style = stroke)
        drawLine(c, Offset(4f * s, 17f * s), Offset(19f * s, 17f * s), strokeWidth = stroke.width, cap = StrokeCap.Round)
    }
}

@Composable
fun LibraryIcon(tint: Color, size: Dp = 18.dp, modifier: Modifier = Modifier) {
    DengyeIcon(tint = tint, size = size, modifier = modifier) { s, stroke, c ->
        drawRoundRect(c, Offset(4f * s, 3f * s), Size(4f * s, 18f * s), CornerRadius(1f * s), style = stroke)
        drawRoundRect(c, Offset(10f * s, 3f * s), Size(4f * s, 18f * s), CornerRadius(1f * s), style = stroke)
        val p = Path().apply {
            moveTo(15.5f * s, 4.5f * s)
            lineTo(19.2f * s, 5.5f * s)
            lineTo(16.6f * s, 21f * s)
            lineTo(13.8f * s, 20.2f * s)
        }
        drawPath(p, c, style = stroke)
    }
}

@Composable
fun ProfileIcon(tint: Color, size: Dp = 18.dp, modifier: Modifier = Modifier) {
    DengyeIcon(tint = tint, size = size, modifier = modifier) { s, stroke, c ->
        drawCircle(c, radius = 3.8f * s, center = Offset(12f * s, 8f * s), style = stroke)
        val p = Path().apply {
            moveTo(5f * s, 20f * s)
            cubicTo(5.8f * s, 15.2f * s, 8.6f * s, 14f * s, 12f * s, 14f * s)
            cubicTo(15.4f * s, 14f * s, 18.2f * s, 15.2f * s, 19f * s, 20f * s)
        }
        drawPath(p, c, style = stroke)
    }
}

@Composable
fun SearchIcon(tint: Color, size: Dp = 17.dp, modifier: Modifier = Modifier) {
    DengyeIcon(tint = tint, size = size, modifier = modifier) { s, stroke, c ->
        drawCircle(c, radius = 6.5f * s, center = Offset(11f * s, 11f * s), style = stroke)
        drawLine(c, Offset(16f * s, 16f * s), Offset(20.2f * s, 20.2f * s), strokeWidth = stroke.width, cap = StrokeCap.Round)
    }
}

@Composable
fun PlusIcon(tint: Color, size: Dp = 15.dp, modifier: Modifier = Modifier) {
    DengyeIcon(tint = tint, size = size, modifier = modifier) { s, stroke, c ->
        drawLine(c, Offset(12f * s, 5f * s), Offset(12f * s, 19f * s), strokeWidth = stroke.width, cap = StrokeCap.Round)
        drawLine(c, Offset(5f * s, 12f * s), Offset(19f * s, 12f * s), strokeWidth = stroke.width, cap = StrokeCap.Round)
    }
}

@Composable
fun BackIcon(tint: Color, size: Dp = 19.dp, modifier: Modifier = Modifier) {
    DengyeIcon(tint = tint, size = size, modifier = modifier) { s, stroke, c ->
        val p = Path().apply {
            moveTo(15f * s, 6f * s)
            lineTo(9f * s, 12f * s)
            lineTo(15f * s, 18f * s)
        }
        drawPath(p, c, style = stroke)
    }
}

@Composable
fun ChevronRightIcon(tint: Color, size: Dp = 16.dp, modifier: Modifier = Modifier) {
    DengyeIcon(tint = tint, size = size, modifier = modifier) { s, stroke, c ->
        val p = Path().apply {
            moveTo(9.5f * s, 6f * s)
            lineTo(15.5f * s, 12f * s)
            lineTo(9.5f * s, 18f * s)
        }
        drawPath(p, c, style = stroke)
    }
}

@Composable
fun CloseIcon(tint: Color, size: Dp = 18.dp, modifier: Modifier = Modifier) {
    DengyeIcon(tint = tint, size = size, modifier = modifier) { s, stroke, c ->
        drawLine(c, Offset(6f * s, 6f * s), Offset(18f * s, 18f * s), strokeWidth = stroke.width, cap = StrokeCap.Round)
        drawLine(c, Offset(18f * s, 6f * s), Offset(6f * s, 18f * s), strokeWidth = stroke.width, cap = StrokeCap.Round)
    }
}

@Composable
fun MoonIcon(tint: Color, size: Dp = 18.dp, modifier: Modifier = Modifier) {
    DengyeIcon(tint = tint, size = size, modifier = modifier) { s, stroke, c ->
        val p = Path().apply {
            moveTo(20.5f * s, 13.2f * s)
            cubicTo(19.6f * s, 17.8f * s, 15.5f * s, 21f * s, 10.8f * s, 20.6f * s)
            cubicTo(6.1f * s, 20.2f * s, 2.8f * s, 16.1f * s, 3.2f * s, 11.4f * s)
            cubicTo(3.5f * s, 7.6f * s, 6.2f * s, 4.4f * s, 9.8f * s, 3.5f * s)
            cubicTo(8.9f * s, 6.8f * s, 9.9f * s, 10.4f * s, 12.6f * s, 12.6f * s)
            cubicTo(14.8f * s, 14.3f * s, 17.8f * s, 14.6f * s, 20.5f * s, 13.2f * s)
            close()
        }
        drawPath(p, c, style = stroke)
    }
}

@Composable
fun SunIcon(tint: Color, size: Dp = 18.dp, modifier: Modifier = Modifier) {
    DengyeIcon(tint = tint, size = size, modifier = modifier) { s, stroke, c ->
        drawCircle(c, radius = 4f * s, center = Offset(12f * s, 12f * s), style = stroke)
        listOf(
            Offset(12f, 2.5f) to Offset(12f, 5f),
            Offset(12f, 19f) to Offset(12f, 21.5f),
            Offset(2.5f, 12f) to Offset(5f, 12f),
            Offset(19f, 12f) to Offset(21.5f, 12f),
            Offset(5.3f, 5.3f) to Offset(7.1f, 7.1f),
            Offset(16.9f, 16.9f) to Offset(18.7f, 18.7f),
            Offset(5.3f, 18.7f) to Offset(7.1f, 16.9f),
            Offset(16.9f, 7.1f) to Offset(18.7f, 5.3f)
        ).forEach { (a, b) ->
            drawLine(c, Offset(a.x * s, a.y * s), Offset(b.x * s, b.y * s), strokeWidth = stroke.width, cap = StrokeCap.Round)
        }
    }
}

@Composable
fun UploadIcon(tint: Color, size: Dp = 24.dp, modifier: Modifier = Modifier) {
    DengyeIcon(tint = tint, size = size, modifier = modifier) { s, stroke, c ->
        drawLine(c, Offset(12f * s, 16f * s), Offset(12f * s, 4.5f * s), strokeWidth = stroke.width, cap = StrokeCap.Round)
        val p = Path().apply {
            moveTo(7.2f * s, 9.2f * s)
            lineTo(12f * s, 4.5f * s)
            lineTo(16.8f * s, 9.2f * s)
        }
        drawPath(p, c, style = stroke)
        drawLine(c, Offset(4.5f * s, 20f * s), Offset(19.5f * s, 20f * s), strokeWidth = stroke.width, cap = StrokeCap.Round)
    }
}

@Composable
fun MoreDotsIcon(tint: Color, size: Dp = 18.dp, modifier: Modifier = Modifier) {
    DengyeIcon(tint = tint, size = size, modifier = modifier) { s, _, c ->
        drawCircle(c, radius = 1.45f * s, center = Offset(5.5f * s, 12f * s))
        drawCircle(c, radius = 1.45f * s, center = Offset(12f * s, 12f * s))
        drawCircle(c, radius = 1.45f * s, center = Offset(18.5f * s, 12f * s))
    }
}

@Composable
fun TocIcon(tint: Color, size: Dp = 19.dp, modifier: Modifier = Modifier) {
    DengyeIcon(tint = tint, size = size, modifier = modifier) { s, stroke, c ->
        drawLine(c, Offset(4f * s, 6.5f * s), Offset(20f * s, 6.5f * s), strokeWidth = stroke.width, cap = StrokeCap.Round)
        drawLine(c, Offset(4f * s, 12f * s), Offset(16f * s, 12f * s), strokeWidth = stroke.width, cap = StrokeCap.Round)
        drawLine(c, Offset(4f * s, 17.5f * s), Offset(18.5f * s, 17.5f * s), strokeWidth = stroke.width, cap = StrokeCap.Round)
    }
}

@Composable
fun TypographyIcon(tint: Color, size: Dp = 19.dp, modifier: Modifier = Modifier) {
    DengyeIcon(tint = tint, size = size, modifier = modifier) { s, stroke, c ->
        drawLine(c, Offset(5f * s, 5.5f * s), Offset(19f * s, 5.5f * s), strokeWidth = stroke.width, cap = StrokeCap.Round)
        drawLine(c, Offset(12f * s, 5.5f * s), Offset(12f * s, 19f * s), strokeWidth = stroke.width, cap = StrokeCap.Round)
        drawLine(c, Offset(9f * s, 19f * s), Offset(15f * s, 19f * s), strokeWidth = stroke.width, cap = StrokeCap.Round)
    }
}

@Composable
fun PageTurnIcon(tint: Color, size: Dp = 19.dp, modifier: Modifier = Modifier) {
    DengyeIcon(tint = tint, size = size, modifier = modifier) { s, stroke, c ->
        val p = Path().apply {
            moveTo(4f * s, 5.5f * s)
            cubicTo(7.5f * s, 4.5f * s, 10.5f * s, 5f * s, 12f * s, 6.8f * s)
            cubicTo(13.5f * s, 5f * s, 16.5f * s, 4.5f * s, 20f * s, 5.5f * s)
            lineTo(20f * s, 18.5f * s)
            cubicTo(16.5f * s, 17.5f * s, 13.5f * s, 18f * s, 12f * s, 19.6f * s)
            cubicTo(10.5f * s, 18f * s, 7.5f * s, 17.5f * s, 4f * s, 18.5f * s)
            close()
        }
        drawPath(p, c, style = stroke)
        drawLine(c, Offset(12f * s, 6.8f * s), Offset(12f * s, 19.5f * s), strokeWidth = stroke.width, cap = StrokeCap.Round)
    }
}

@Composable
fun BookmarkIcon(tint: Color, filled: Boolean = false, size: Dp = 18.dp, modifier: Modifier = Modifier) {
    DengyeIcon(tint = tint, size = size, modifier = modifier) { s, stroke, c ->
        val p = Path().apply {
            moveTo(6.5f * s, 4f * s)
            lineTo(17.5f * s, 4f * s)
            lineTo(17.5f * s, 20.5f * s)
            lineTo(12f * s, 16.2f * s)
            lineTo(6.5f * s, 20.5f * s)
            close()
        }
        if (filled) drawPath(p, c) else drawPath(p, c, style = stroke)
    }
}

@Composable
fun HighlightIcon(tint: Color, size: Dp = 17.dp, modifier: Modifier = Modifier) {
    DengyeIcon(tint = tint, size = size, modifier = modifier) { s, stroke, c ->
        val p = Path().apply {
            moveTo(14.5f * s, 4.5f * s)
            lineTo(19.5f * s, 9.5f * s)
            lineTo(10f * s, 19f * s)
            lineTo(5f * s, 19f * s)
            lineTo(5f * s, 14f * s)
            close()
        }
        drawPath(p, c, style = stroke)
        drawLine(c, Offset(4f * s, 21f * s), Offset(20f * s, 21f * s), strokeWidth = stroke.width, cap = StrokeCap.Round)
    }
}

@Composable
fun NoteIcon(tint: Color, size: Dp = 17.dp, modifier: Modifier = Modifier) {
    DengyeIcon(tint = tint, size = size, modifier = modifier) { s, stroke, c ->
        val p = Path().apply {
            moveTo(20f * s, 14.5f * s)
            cubicTo(20f * s, 15.8f * s, 19f * s, 16.8f * s, 17.6f * s, 16.8f * s)
            lineTo(8.5f * s, 16.8f * s)
            lineTo(4.2f * s, 20.5f * s)
            lineTo(4.2f * s, 6.2f * s)
            cubicTo(4.2f * s, 4.9f * s, 5.2f * s, 4f * s, 6.5f * s, 4f * s)
            lineTo(17.6f * s, 4f * s)
            cubicTo(19f * s, 4f * s, 20f * s, 4.9f * s, 20f * s, 6.2f * s)
            close()
        }
        drawPath(p, c, style = stroke)
    }
}

@Composable
fun CopyIcon(tint: Color, size: Dp = 17.dp, modifier: Modifier = Modifier) {
    DengyeIcon(tint = tint, size = size, modifier = modifier) { s, stroke, c ->
        drawRoundRect(c, Offset(9f * s, 9f * s), Size(11f * s, 11f * s), CornerRadius(2.2f * s), style = stroke)
        val p = Path().apply {
            moveTo(5.8f * s, 15f * s)
            lineTo(4.8f * s, 15f * s)
            cubicTo(4.2f * s, 15f * s, 3.8f * s, 14.5f * s, 3.8f * s, 13.8f * s)
            lineTo(3.8f * s, 5.2f * s)
            cubicTo(3.8f * s, 4.4f * s, 4.4f * s, 3.8f * s, 5.2f * s, 3.8f * s)
            lineTo(13.8f * s, 3.8f * s)
            cubicTo(14.5f * s, 3.8f * s, 15f * s, 4.2f * s, 15f * s, 4.8f * s)
            lineTo(15f * s, 5.8f * s)
        }
        drawPath(p, c, style = stroke)
    }
}

@Composable
fun TrashIcon(tint: Color, size: Dp = 17.dp, modifier: Modifier = Modifier) {
    DengyeIcon(tint = tint, size = size, modifier = modifier) { s, stroke, c ->
        drawLine(c, Offset(4f * s, 6.8f * s), Offset(20f * s, 6.8f * s), strokeWidth = stroke.width, cap = StrokeCap.Round)
        drawLine(c, Offset(9.2f * s, 4f * s), Offset(14.8f * s, 4f * s), strokeWidth = stroke.width, cap = StrokeCap.Round)
        val p = Path().apply {
            moveTo(6.2f * s, 6.8f * s)
            lineTo(7.2f * s, 19.6f * s)
            cubicTo(7.3f * s, 20.4f * s, 8f * s, 21f * s, 8.8f * s, 21f * s)
            lineTo(15.2f * s, 21f * s)
            cubicTo(16f * s, 21f * s, 16.7f * s, 20.4f * s, 16.8f * s, 19.6f * s)
            lineTo(17.8f * s, 6.8f * s)
        }
        drawPath(p, c, style = stroke)
    }
}

/**
 * 双灯相映「共读层」图标：两盏交叠圆灯，开启时柔和点亮
 */
@Composable
fun CoReadIcon(tint: Color, active: Boolean = false, size: Dp = 18.dp, modifier: Modifier = Modifier) {
    DengyeIcon(tint = tint, size = size, modifier = modifier) { s, stroke, c ->
        if (active) {
            drawCircle(c.copy(alpha = 0.22f), radius = 5.2f * s, center = Offset(9.2f * s, 12f * s))
            drawCircle(c.copy(alpha = 0.18f), radius = 5.2f * s, center = Offset(14.8f * s, 12f * s))
        }
        drawCircle(c, radius = 5.2f * s, center = Offset(9.2f * s, 12f * s), style = stroke)
        drawCircle(c, radius = 5.2f * s, center = Offset(14.8f * s, 12f * s), style = stroke)
    }
}

@Composable
fun StatsIcon(tint: Color, size: Dp = 18.dp, modifier: Modifier = Modifier) {
    DengyeIcon(tint = tint, size = size, modifier = modifier) { s, stroke, c ->
        drawLine(c, Offset(5.5f * s, 19f * s), Offset(5.5f * s, 13f * s), strokeWidth = stroke.width, cap = StrokeCap.Round)
        drawLine(c, Offset(12f * s, 19f * s), Offset(12f * s, 6f * s), strokeWidth = stroke.width, cap = StrokeCap.Round)
        drawLine(c, Offset(18.5f * s, 19f * s), Offset(18.5f * s, 10f * s), strokeWidth = stroke.width, cap = StrokeCap.Round)
        drawLine(c, Offset(3.5f * s, 19f * s), Offset(20.5f * s, 19f * s), strokeWidth = stroke.width, cap = StrokeCap.Round)
    }
}

@Composable
fun AppearanceIcon(tint: Color, size: Dp = 18.dp, modifier: Modifier = Modifier) {
    DengyeIcon(tint = tint, size = size, modifier = modifier) { s, stroke, c ->
        drawCircle(c, radius = 7.5f * s, center = Offset(12f * s, 12f * s), style = stroke)
        drawCircle(c, radius = 1.3f * s, center = Offset(9.2f * s, 10f * s))
        drawCircle(c, radius = 1.3f * s, center = Offset(14.8f * s, 10f * s))
        drawCircle(c, radius = 1.3f * s, center = Offset(12f * s, 14.8f * s))
    }
}

@Composable
fun LayoutTuneIcon(tint: Color, size: Dp = 18.dp, modifier: Modifier = Modifier) {
    DengyeIcon(tint = tint, size = size, modifier = modifier) { s, stroke, c ->
        drawLine(c, Offset(4f * s, 7f * s), Offset(20f * s, 7f * s), strokeWidth = stroke.width, cap = StrokeCap.Round)
        drawLine(c, Offset(4f * s, 12f * s), Offset(20f * s, 12f * s), strokeWidth = stroke.width, cap = StrokeCap.Round)
        drawLine(c, Offset(4f * s, 17f * s), Offset(20f * s, 17f * s), strokeWidth = stroke.width, cap = StrokeCap.Round)
        drawCircle(c, radius = 1.7f * s, center = Offset(9f * s, 7f * s))
        drawCircle(c, radius = 1.7f * s, center = Offset(15.5f * s, 12f * s))
        drawCircle(c, radius = 1.7f * s, center = Offset(8f * s, 17f * s))
    }
}

@Composable
fun GridTuneIcon(tint: Color, size: Dp = 16.dp, modifier: Modifier = Modifier) {
    DengyeIcon(tint = tint, size = size, modifier = modifier) { s, stroke, c ->
        drawRoundRect(c, Offset(4f * s, 4f * s), Size(6.5f * s, 6.5f * s), CornerRadius(1.5f * s), style = stroke)
        drawRoundRect(c, Offset(13.5f * s, 4f * s), Size(6.5f * s, 6.5f * s), CornerRadius(1.5f * s), style = stroke)
        drawRoundRect(c, Offset(4f * s, 13.5f * s), Size(6.5f * s, 6.5f * s), CornerRadius(1.5f * s), style = stroke)
        drawRoundRect(c, Offset(13.5f * s, 13.5f * s), Size(6.5f * s, 6.5f * s), CornerRadius(1.5f * s), style = stroke)
    }
}

@Composable
fun EyeOffIcon(tint: Color, size: Dp = 16.dp, modifier: Modifier = Modifier) {
    DengyeIcon(tint = tint, size = size, modifier = modifier) { s, stroke, c ->
        val p = Path().apply {
            moveTo(3f * s, 12f * s)
            cubicTo(6f * s, 6.8f * s, 18f * s, 6.8f * s, 21f * s, 12f * s)
            cubicTo(18f * s, 17.2f * s, 6f * s, 17.2f * s, 3f * s, 12f * s)
        }
        drawPath(p, c, style = stroke)
        drawLine(c, Offset(4.5f * s, 4.5f * s), Offset(19.5f * s, 19.5f * s), strokeWidth = stroke.width, cap = StrokeCap.Round)
    }
}

@Composable
fun FlagSparkIcon(tint: Color, size: Dp = 15.dp, modifier: Modifier = Modifier) {
    DengyeIcon(tint = tint, size = size, modifier = modifier) { s, stroke, c ->
        drawLine(c, Offset(6f * s, 20f * s), Offset(6f * s, 4.5f * s), strokeWidth = stroke.width, cap = StrokeCap.Round)
        val p = Path().apply {
            moveTo(6f * s, 5f * s)
            lineTo(18f * s, 7.5f * s)
            lineTo(14.5f * s, 11.2f * s)
            lineTo(18f * s, 14f * s)
            lineTo(6f * s, 14.5f * s)
        }
        drawPath(p, c, style = stroke)
    }
}

@Composable
fun SettingsIcon(tint: Color, size: Dp = 18.dp, modifier: Modifier = Modifier) {
    DengyeIcon(tint = tint, size = size, modifier = modifier) { s, stroke, c ->
        drawCircle(c, radius = 3.2f * s, center = Offset(12f * s, 12f * s), style = stroke)
        drawCircle(c, radius = 7.4f * s, center = Offset(12f * s, 12f * s), style = stroke)
        drawLine(c, Offset(12f * s, 2.5f * s), Offset(12f * s, 4.6f * s), strokeWidth = stroke.width, cap = StrokeCap.Round)
        drawLine(c, Offset(12f * s, 19.4f * s), Offset(12f * s, 21.5f * s), strokeWidth = stroke.width, cap = StrokeCap.Round)
        drawLine(c, Offset(2.5f * s, 12f * s), Offset(4.6f * s, 12f * s), strokeWidth = stroke.width, cap = StrokeCap.Round)
        drawLine(c, Offset(19.4f * s, 12f * s), Offset(21.5f * s, 12f * s), strokeWidth = stroke.width, cap = StrokeCap.Round)
    }
}

@Composable
fun ServerIcon(tint: Color, size: Dp = 18.dp, modifier: Modifier = Modifier) {
    DengyeIcon(tint = tint, size = size, modifier = modifier) { s, stroke, c ->
        drawRoundRect(c, Offset(4f * s, 4.5f * s), Size(16f * s, 6f * s), CornerRadius(1.2f * s), style = stroke)
        drawRoundRect(c, Offset(4f * s, 13.5f * s), Size(16f * s, 6f * s), CornerRadius(1.2f * s), style = stroke)
        drawCircle(c, radius = 1f * s, center = Offset(8f * s, 7.5f * s))
        drawCircle(c, radius = 1f * s, center = Offset(8f * s, 16.5f * s))
        drawLine(c, Offset(12f * s, 7.5f * s), Offset(17f * s, 7.5f * s), strokeWidth = stroke.width, cap = StrokeCap.Round)
        drawLine(c, Offset(12f * s, 16.5f * s), Offset(17f * s, 16.5f * s), strokeWidth = stroke.width, cap = StrokeCap.Round)
    }
}

@Composable
fun LogoutIcon(tint: Color, size: Dp = 17.dp, modifier: Modifier = Modifier) {
    DengyeIcon(tint = tint, size = size, modifier = modifier) { s, stroke, c ->
        val p = Path().apply {
            moveTo(9.5f * s, 4.5f * s)
            lineTo(5f * s, 4.5f * s)
            lineTo(5f * s, 19.5f * s)
            lineTo(9.5f * s, 19.5f * s)
        }
        drawPath(p, c, style = stroke)
        drawLine(c, Offset(9.5f * s, 12f * s), Offset(20f * s, 12f * s), strokeWidth = stroke.width, cap = StrokeCap.Round)
        val arrow = Path().apply {
            moveTo(15.5f * s, 7.8f * s)
            lineTo(20f * s, 12f * s)
            lineTo(15.5f * s, 16.2f * s)
        }
        drawPath(arrow, c, style = stroke)
    }
}

@Composable
fun KeyIcon(tint: Color, size: Dp = 17.dp, modifier: Modifier = Modifier) {
    DengyeIcon(tint = tint, size = size, modifier = modifier) { s, stroke, c ->
        drawCircle(c, radius = 4f * s, center = Offset(8f * s, 14f * s), style = stroke)
        drawLine(c, Offset(11f * s, 11f * s), Offset(19.5f * s, 4.5f * s), strokeWidth = stroke.width, cap = StrokeCap.Round)
        drawLine(c, Offset(16.5f * s, 6.8f * s), Offset(19.2f * s, 9.6f * s), strokeWidth = stroke.width, cap = StrokeCap.Round)
    }
}

@Composable
fun CameraIcon(tint: Color, size: Dp = 17.dp, modifier: Modifier = Modifier) {
    DengyeIcon(tint = tint, size = size, modifier = modifier) { s, stroke, c ->
        drawRoundRect(c, Offset(3.5f * s, 7f * s), Size(17f * s, 12.5f * s), CornerRadius(1.8f * s), style = stroke)
        val top = Path().apply {
            moveTo(8f * s, 7f * s)
            lineTo(9.8f * s, 4.5f * s)
            lineTo(14.2f * s, 4.5f * s)
            lineTo(16f * s, 7f * s)
        }
        drawPath(top, c, style = stroke)
        drawCircle(c, radius = 3.2f * s, center = Offset(12f * s, 13.2f * s), style = stroke)
    }
}

@Composable
fun RotateRightIcon(tint: Color, size: Dp = 18.dp, modifier: Modifier = Modifier) {
    DengyeIcon(tint = tint, size = size, modifier = modifier) { s, stroke, c ->
        drawArc(
            color = c,
            startAngle = -65f,
            sweepAngle = 290f,
            useCenter = false,
            topLeft = Offset(4.5f * s, 4.5f * s),
            size = Size(15f * s, 15f * s),
            style = stroke
        )
        val arrow = Path().apply {
            moveTo(15f * s, 3f * s)
            lineTo(18.5f * s, 6.2f * s)
            lineTo(14.5f * s, 8.6f * s)
        }
        drawPath(arrow, c, style = stroke)
    }
}

@Composable
fun RefreshIcon(tint: Color, size: Dp = 17.dp, modifier: Modifier = Modifier) {
    DengyeIcon(tint = tint, size = size, modifier = modifier) { s, stroke, c ->
        drawArc(c, startAngle = -35f, sweepAngle = 240f, useCenter = false, topLeft = Offset(4.5f * s, 4.5f * s), size = Size(15f * s, 15f * s), style = stroke)
        val p1 = Path().apply {
            moveTo(16.2f * s, 4.2f * s)
            lineTo(19.4f * s, 7.6f * s)
            lineTo(15.2f * s, 8.6f * s)
        }
        drawPath(p1, c, style = stroke)
    }
}

@Composable
fun CheckIcon(tint: Color, size: Dp = 17.dp, modifier: Modifier = Modifier) {
    DengyeIcon(tint = tint, size = size, modifier = modifier) { s, stroke, c ->
        val p = Path().apply {
            moveTo(5f * s, 12.5f * s)
            lineTo(10f * s, 17.5f * s)
            lineTo(19.5f * s, 6.8f * s)
        }
        drawPath(p, c, style = stroke)
    }
}

@Composable
fun ShieldIcon(tint: Color, size: Dp = 17.dp, modifier: Modifier = Modifier) {
    DengyeIcon(tint = tint, size = size, modifier = modifier) { s, stroke, c ->
        val p = Path().apply {
            moveTo(12f * s, 3.5f * s)
            lineTo(19.5f * s, 6.2f * s)
            lineTo(18.5f * s, 13.5f * s)
            cubicTo(17.8f * s, 17f * s, 15.2f * s, 19.5f * s, 12f * s, 21f * s)
            cubicTo(8.8f * s, 19.5f * s, 6.2f * s, 17f * s, 5.5f * s, 13.5f * s)
            lineTo(4.5f * s, 6.2f * s)
            close()
        }
        drawPath(p, c, style = stroke)
    }
}
