package com.readingtogether.reader.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.readingtogether.reader.data.BookItem
import com.readingtogether.reader.ui.theme.VresoSans

private enum class Jacket(val paper: Color, val ink: Color, val accent: Color) {
    RIDGES(Color(0xFFECE4CC), Color(0xFF24453F), Color(0xFFC55035)),
    ORBIT(Color(0xFF243850), Color(0xFFFEEDD0), Color(0xFFF2B05C)),
    ARCH(Color(0xFF923F33), Color(0xFFFFEBD4), Color(0xFFE8A274)),
    LEAVES(Color(0xFFD4DEC9), Color(0xFF143E37), Color(0xFFC56A3D)),
    SEA(Color(0xFFD9E7EB), Color(0xFF20405E), Color(0xFF427A94)),
    SUN(Color(0xFFF2C46F), Color(0xFF472E2A), Color(0xFFB74830))
}

/** The same publication keeps its design across screens, restarts and theme changes. */
@Composable
internal fun DefaultBookCover(book: BookItem, modifier: Modifier) {
    val title = book.displayTitle.ifBlank { book.title }
    val hash = 31 * book.title.hashCode() + book.author.hashCode()
    val art = Jacket.entries[(hash xor (hash ushr 17)).mod(Jacket.entries.size)]
    BoxWithConstraints(modifier.clearAndSetSemantics { contentDescription = book.title }) {
        val edge = minOf(maxWidth, maxHeight * .67f)
        val font = with(LocalDensity.current) {
            (edge * when { title.length <= 5 -> .154f; title.length <= 12 -> .128f; else -> .103f }).toSp()
        }
        Canvas(Modifier.matchParentSize()) {
            val w = size.width
            val h = size.height
            val ink = art.ink
            val accent = art.accent
            fun at(x: Float, y: Float) = Offset(w * x, h * y)
            drawRect(art.paper)
            when (art) {
                Jacket.RIDGES -> {
                    drawCircle(accent, w * .126f, at(.69f, .57f))
                    repeat(4) { i ->
                        val bottom = (.80f + i * .073f) * h
                        val shift = i * .21f * w
                        drawPath(Path().apply {
                            moveTo(0f, bottom - .15f * h)
                            cubicTo(.23f*w + shift, bottom - .36f*h, .32f*w, bottom + .14f*h, w, bottom - .16f*h)
                            lineTo(w, h); lineTo(0f, h); close()
                        }, androidx.compose.ui.graphics.lerp(art.paper, ink, .27f + .23f * i))
                    }
                }
                Jacket.ORBIT -> {
                    val pivot = at(.54f, .74f)
                    drawCircle(accent, w * .16f, pivot)
                    repeat(8) { i ->
                        rotate(14f * i - 62f, pivot) {
                            drawOval(ink.copy(alpha = .65f), pivot - Offset(.58f*w, .21f*w),
                                Size(1.16f*w, .42f*w), style = Stroke(w * .005f))
                        }
                    }
                    drawCircle(ink, w * .041f, at(.22f, .51f))
                }
                Jacket.ARCH -> {
                    for (i in 0..7) {
                        val r = (.43f - i * .044f) * w
                        val center = at(.5f, .77f)
                        drawArc(if (i == 7) ink else accent, 180f, 180f, false,
                            center - Offset(r, r), Size(2*r, 2*r), style = Stroke(w * .012f))
                        for (side in listOf(-1, 1)) {
                            val p = center + Offset(side*r, 0f)
                            drawLine(accent, p, p.copy(y = h), w * .012f)
                        }
                    }
                    drawCircle(ink, w * .06f, at(.5f, .82f))
                }
                Jacket.LEAVES -> {
                    val start = at(.12f, 1.02f)
                    val end = at(.8f, .48f)
                    drawLine(ink, start, end, w * .01f)
                    repeat(8) { i ->
                        val p = start + (end - start) * (.08f + .118f * i)
                        val sign = if (i % 2 == 0) 1 else -1
                        rotate(if (sign == 1) -8f else 72f, p) {
                            val r = sign * w * (.38f - i * .018f)
                            drawPath(Path().apply {
                                moveTo(p.x, p.y)
                                relativeCubicTo(r*.25f, -w*.13f, r*.68f, -w*.09f, r, 0f)
                                relativeCubicTo(-r*.36f, w*.11f, -r*.8f, w*.09f, -r, 0f)
                            }, if (i == 5) accent else ink.copy(alpha = .9f - i * .045f))
                        }
                    }
                }
                Jacket.SEA -> {
                    drawCircle(Color.White, w * .16f, at(.36f,.63f))
                    repeat(19) { i ->
                        val y = (.62f + .024f * i) * h
                        drawPath(Path().apply {
                            moveTo(0f, y)
                            cubicTo(.35f*w, y + .14f*h, .72f*w, y - .15f*h, w, y - .03f*h)
                        }, if (i % 4 == 0) ink else accent, style = Stroke(w * (.005f + i * .0008f)))
                    }
                }
                Jacket.SUN -> {
                    drawCircle(accent, w * .34f, at(.5f,.73f))
                    repeat(12) { i ->
                        val y = .726f + .024f * i
                        drawLine(art.paper, at(0f,y), at(1f,y), w * (.006f + .0025f*i))
                    }
                    drawCircle(ink, w * .32f, at(.2f,1.08f))
                }
            }
            drawRect(Brush.horizontalGradient(0f to Color.Black.copy(alpha = .12f),
                .035f to Color.Transparent, .05f to Color.Black.copy(alpha = .055f), .07f to Color.Transparent))
        }
        Column(Modifier.padding(start = edge * .105f, end = edge * .07f, top = edge * .125f)) {
            Text(title, color = art.ink, fontFamily = VresoSans, fontWeight = FontWeight.SemiBold,
                fontSize = font, lineHeight = font * 1.22f, maxLines = 3, overflow = TextOverflow.Ellipsis)
            if (edge >= 50.dp && book.author.isNotBlank()) {
                Spacer(Modifier.height(edge * .043f))
                val byline = with(LocalDensity.current) { (edge * .079f).toSp() }
                Text(book.author, color = art.ink.copy(alpha = .82f), fontFamily = VresoSans,
                    fontSize = byline, lineHeight = byline * 1.2f, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}
