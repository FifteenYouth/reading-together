package com.readingtogether.reader.ui.screens

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.CancellationException
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.center
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import com.readingtogether.reader.data.BookAnnotation
import com.readingtogether.reader.data.HighlightColor
import com.readingtogether.reader.data.HighlightStyle
import java.util.UUID
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin

/** crop is the visible region of the original uncropped page, in unit coordinates. */
internal data class PdfFrame(val bitmap: Bitmap, val crop: Rect = Rect(0f, 0f, 1f, 1f)) {
    val aspect get() = bitmap.width.toFloat() / bitmap.height
}

// The existing local and cloud annotation stores carry two ordered Int anchors.
// PDF anchors are geometric: pack two normalized 15-bit coordinates per endpoint.
// The version prefix keeps text offsets and imported WeRead annotations distinct.
private const val LINE_PREFIX = "pdf-line-v1-"
private const val UNIT = 32767
private fun pack(point: Offset): Int =
    ((point.y.coerceIn(0f, 1f) * UNIT).roundToInt() shl 15) or
        (point.x.coerceIn(0f, 1f) * UNIT).roundToInt()

internal fun BookAnnotation.pdfLine(): Pair<Offset, Offset>? {
    if (!id.startsWith(LINE_PREFIX) || !isAnchored || endOffset >= (1 shl 30)) return null
    fun unpack(point: Int) = Offset((point and UNIT).toFloat() / UNIT, (point shr 15).toFloat() / UNIT)
    return unpack(startOffset) to unpack(endOffset)
}

internal class PdfViewport {
    var scale by mutableFloatStateOf(1f)
        private set
    var pan by mutableStateOf(Offset.Zero)
        private set
    var size by mutableStateOf(Size.Zero)
    var aspect by mutableFloatStateOf(1f)
    val bounds: Rect get() {
        val w = minOf(size.width, size.height * aspect) * scale
        return Rect(size.center + pan - Offset(w, w / aspect) / 2f, Size(w, w / aspect))
    }

    fun reset() {
        scale = 1f
        pan = Offset.Zero
    }

    fun transform(factor: Float, pivot: Offset = size.center, delta: Offset = Offset.Zero) {
        val next = (scale * factor).coerceIn(1f, 5f)
        if (next <= 1.01f) return reset()
        val focus = pivot - size.center
        val moved = focus + (pan - focus) * (next / scale) + delta
        scale = next
        val area = bounds
        val x = ((area.width - size.width) / 2f).coerceAtLeast(0f)
        val y = ((area.height - size.height) / 2f).coerceAtLeast(0f)
        pan = Offset(moved.x.coerceIn(-x, x), moved.y.coerceIn(-y, y))
    }

    fun project(point: Offset, crop: Rect): Offset {
        val area = bounds
        return area.topLeft + Offset((point.x - crop.left) * area.width / crop.width,
            (point.y - crop.top) * area.height / crop.height)
    }

    fun original(point: Offset, crop: Rect): Offset {
        val area = bounds
        return crop.topLeft + Offset(((point.x - area.left) / area.width).coerceIn(0f, 1f) * crop.width,
            ((point.y - area.top) / area.height).coerceIn(0f, 1f) * crop.height)
    }
}

private fun DrawScope.pdfStroke(a: Offset, b: Offset, color: Color, style: HighlightStyle, scale: Float) {
    val thickness = 1.8.dp.toPx() * scale
    when (style) {
        HighlightStyle.MARKER -> drawLine(color.copy(alpha = .38f), a, b, thickness * 7, StrokeCap.Round)
        HighlightStyle.UNDERLINE -> drawLine(color, a, b, thickness, StrokeCap.Round)
        HighlightStyle.WAVE -> {
            val line = b - a
            val length = line.getDistance().coerceAtLeast(1f)
            val normal = Offset(-line.y, line.x) / length
            val count = (length / thickness).roundToInt().coerceIn(2, 4096)
            val path = Path().apply {
                moveTo(a.x, a.y)
                for (i in 1..count) {
                    val point = a + line * (i.toFloat() / count) + normal * (sin(i * 1.2f) * thickness)
                    lineTo(point.x, point.y)
                }
            }
            drawPath(path, color, style = Stroke(thickness))
        }
    }
}

@Composable
internal fun PdfPageSurface(
    frame: PdfFrame, viewport: PdfViewport, page: Int, bookId: String, paged: Boolean,
    drawing: Boolean, marks: List<BookAnnotation>, filter: ColorFilter?, modifier: Modifier,
    onTurn: (Int) -> Unit, onTap: (Float) -> Unit, onMark: (BookAnnotation) -> Unit,
    onSelect: (BookAnnotation) -> Unit,
    path: String? = null, selecting: Boolean = false,
    onQuote: (BookAnnotation) -> Unit = {}
) {
    val context = LocalContext.current
    val latestQuote by rememberUpdatedState(onQuote)
    val textMarks = remember(marks, page) { marks.filter { it.chapterIndex == page && it.isPdfText } }
    var layer by remember(path, page) { mutableStateOf<PdfTextLayer?>(null) }
    var selectingDrag by remember(frame, page, selecting) { mutableStateOf<Pair<Offset, Offset>?>(null) }
    var request by remember(frame, page, selecting, drawing) { mutableStateOf<Pair<Offset, Offset>?>(null) }
    val needText = textMarks.isNotEmpty() || selectingDrag != null || request != null
    LaunchedEffect(path, page, needText) {
        if (path != null && needText && layer == null) {
            layer = try { readPdfText(context, path, page) }
            catch (cancel: CancellationException) { throw cancel }
            catch (_: Exception) { PdfTextLayer(emptyList()) }
            catch (_: LinkageError) { PdfTextLayer(emptyList()) }
        }
    }
    LaunchedEffect(request, layer) {
        val range = request ?: return@LaunchedEffect
        val text = layer ?: return@LaunchedEffect
        val quote = text.select(bookId, page, range.first, range.second)
        if (quote != null) latestQuote(quote)
        else android.widget.Toast.makeText(context, if (text.glyphs.isEmpty()) "本页没有可选文字，可用划线添加想法"
            else "请从文字上开始选择", android.widget.Toast.LENGTH_SHORT).show()
        request = null
    }
    val highlights by rememberUpdatedState(remember(textMarks, layer) {
        textMarks.flatMap { mark -> layer?.boxes(mark).orEmpty().map { mark to it } }
    })
    val bitmap = remember(frame) { frame.bitmap.asImageBitmap() }
    val latestTurn by rememberUpdatedState(onTurn)
    val latestTap by rememberUpdatedState(onTap)
    val latestMark by rememberUpdatedState(onMark)
    val latestSelect by rememberUpdatedState(onSelect)
    val lines by rememberUpdatedState(remember(marks, page) {
        marks.filter { it.chapterIndex == page }.mapNotNull { mark -> mark.pdfLine()?.let { mark to it } }
    })
    var draft by remember(page, drawing, frame) { mutableStateOf<Pair<Offset, Offset>?>(null) }
    Canvas(modifier.clipToBounds().onSizeChanged {
        viewport.size = it.toSize()
        viewport.aspect = frame.aspect
    }.semantics {
        contentDescription = "PDF 第 ${page + 1} 页"
        stateDescription = "缩放 ${(viewport.scale * 100).roundToInt()}%"
    }.pointerInput(page, frame, viewport, paged, drawing, selecting, path) {
        // Claim only multitouch, drawing, zoomed panning or horizontal page drags.
        // At 1x a vertical drag goes to LazyColumn. A pinch must never also turn a page.
        awaitEachGesture {
            val down = awaitFirstDown(false, PointerEventPass.Initial)
            var multi = false
            var dragging = false
            var last = down.position
            val start = down.position
            val canSelect = !drawing && path != null && viewport.bounds.contains(start)
            if (canSelect && selecting) {
                val point = viewport.original(start, frame.crop)
                selectingDrag = point to point
            }
            do {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                val fingers = event.changes.count { it.pressed }
                if (fingers >= 2) {
                    multi = true
                    selectingDrag = null
                    draft = null
                    val pivot = event.calculateCentroid(useCurrent = false)
                    if (pivot.isSpecified) viewport.transform(event.calculateZoom(), pivot, event.calculatePan())
                } else if (!multi) {
                    val pos = event.changes.first().position
                    val move = pos - start
                    if (selectingDrag != null) {
                        dragging = true
                        selectingDrag = viewport.original(start, frame.crop) to viewport.original(pos, frame.crop)
                    } else if (!dragging && move.getDistance() > viewConfiguration.touchSlop) {
                        dragging = drawing || viewport.scale > 1f || (paged && abs(move.x) > abs(move.y))
                    }
                    if (dragging && selectingDrag == null) {
                        if (drawing && viewport.bounds.contains(start)) {
                            draft = start to pos
                        } else if (viewport.scale > 1f) viewport.transform(1f, delta = pos - last)
                    }
                    last = pos
                }
                if (multi || dragging) event.changes.forEach { it.consume() }
            } while (event.changes.any { it.pressed })
            val stroke = draft
            draft = null
            if (!multi && selectingDrag != null) {
                request = selectingDrag
                selectingDrag = null
            } else if (!multi && dragging) {
                val distance = last - start
                if (drawing && stroke != null && distance.getDistance() >= 6.dp.toPx()) {
                    val a = pack(viewport.original(start, frame.crop))
                    val b = pack(viewport.original(last, frame.crop))
                    if (a != b) latestMark(BookAnnotation(
                        id = LINE_PREFIX + UUID.randomUUID(), bookId = bookId,
                        chapterIndex = page, chapterTitle = "第 ${page + 1} 页",
                        startOffset = minOf(a, b), endOffset = maxOf(a, b),
                        quoteText = "PDF 页面标记 · 距页顶 ${(viewport.original(start, frame.crop).y * 100).roundToInt()}%",
                        color = HighlightColor.MAPLE, style = HighlightStyle.UNDERLINE
                    ))
                } else if (!drawing && paged && viewport.scale == 1f &&
                    abs(distance.x) >= 36.dp.toPx() && abs(distance.x) > abs(distance.y)) {
                    latestTurn(if (distance.x < 0) 1 else -1)
                }
            }
        }
    }.pointerInput(page, frame, viewport, drawing, selecting, path) {
        detectTapGestures(
            onLongPress = if (path == null || drawing || selecting) null else { point ->
                if (viewport.bounds.contains(point)) {
                    val origin = viewport.original(point, frame.crop)
                    selectingDrag = origin to origin
                }
            },
            onDoubleTap = { if (viewport.scale > 1f) viewport.reset() else viewport.transform(2.25f, it) },
            onTap = { tap ->
                val original = viewport.original(tap, frame.crop)
                val text = highlights.lastOrNull { it.second.contains(original) }?.first
                val selected = lines.lastOrNull { (_, endpoints) ->
                    val a = viewport.project(endpoints.first, frame.crop)
                    val vector = viewport.project(endpoints.second, frame.crop) - a
                    val v = tap - a
                    val t = ((v.x * vector.x + v.y * vector.y) / vector.getDistanceSquared().coerceAtLeast(1f))
                        .coerceIn(0f, 1f)
                    (v - vector * t).getDistance() < 14.dp.toPx()
                }
                if (text != null && viewport.bounds.contains(tap)) latestSelect(text)
                else if (selected != null && viewport.bounds.contains(tap)) latestSelect(selected.first)
                else if (!drawing) latestTap(tap.x / size.width)
            }
        )
    }) {
        val area = viewport.bounds
        if (area.width <= 0 || area.height <= 0) return@Canvas
        drawImage(bitmap, dstOffset = IntOffset(area.left.roundToInt(), area.top.roundToInt()),
            dstSize = IntSize(area.width.roundToInt(), area.height.roundToInt()),
            colorFilter = filter, filterQuality = FilterQuality.Medium)
        clipRect(area.left, area.top, area.right, area.bottom) {
            fun paintBox(box: Rect, color: Color) {
                val tl = viewport.project(box.topLeft, frame.crop)
                val br = viewport.project(box.bottomRight, frame.crop)
                drawRect(color.copy(alpha = .36f), tl, Size(br.x - tl.x, br.y - tl.y))
            }
            for ((mark, box) in highlights) {
                val tint = mark.color.color(filter != null)
                if (mark.style == HighlightStyle.MARKER) paintBox(box, tint)
                else pdfStroke(viewport.project(box.bottomLeft, frame.crop), viewport.project(box.bottomRight, frame.crop),
                    tint, mark.style, viewport.scale)
            }
            (selectingDrag ?: request)?.let { (start, end) ->
                val text = layer
                val selection = text?.select(bookId, page, start, end)
                if (text != null && selection != null) {
                    text.boxes(selection).forEach { paintBox(it, HighlightColor.LAMP.lightColor) }
                } else {
                    drawLine(HighlightColor.LAMP.lightColor, viewport.project(start, frame.crop),
                        viewport.project(end, frame.crop), 6.dp.toPx(), StrokeCap.Round)
                }
            }
            for ((mark, endpoints) in lines) {
                pdfStroke(viewport.project(endpoints.first, frame.crop), viewport.project(endpoints.second, frame.crop),
                    mark.color.color(filter != null), mark.style, viewport.scale)
            }
            draft?.let { pdfStroke(it.first, it.second, HighlightColor.MAPLE.lightColor, HighlightStyle.UNDERLINE, viewport.scale) }
        }
    }
}
