package com.readingtogether.reader.ui.screens

import android.graphics.Bitmap
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalDensity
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

private data class PdfRange(val start: Offset, val end: Offset, val wholeLine: Boolean = true)

private data class PdfHighlight(val mark: BookAnnotation, val boxes: List<Rect>)

// Measure in screen pixels, including the actual bottom edge of an underline.
// The nearest row wins when finger-sized targets overlap in small print.
private fun PdfViewport.markAt(
    tap: Offset, crop: Rect, radius: Float, highlights: List<PdfHighlight>,
    lines: List<Pair<BookAnnotation, Pair<Offset, Offset>>>
): BookAnnotation? {
    var best = radius * radius
    var found: BookAnnotation? = null
    fun consider(mark: BookAnnotation, delta: Offset) {
        val distance = delta.getDistanceSquared()
        if (distance < best || (distance == best && mark.updatedAt >= (found?.updatedAt ?: 0L))) {
            best = distance
            found = mark
        }
    }
    for ((mark, boxes) in highlights) {
        for (box in boxes) {
            val tl = project(box.topLeft, crop)
            val br = project(box.bottomRight, crop)
            val closest = Offset(tap.x.coerceIn(tl.x, br.x), tap.y.coerceIn(tl.y, br.y))
            consider(mark, tap - closest)
        }
    }
    for ((mark, endpoints) in lines) {
        val a = project(endpoints.first, crop)
        val vector = project(endpoints.second, crop) - a
        val v = tap - a
        val t = ((v.x * vector.x + v.y * vector.y) / vector.getDistanceSquared().coerceAtLeast(1f))
            .coerceIn(0f, 1f)
        consider(mark, v - vector * t)
    }
    return found
}

@Composable
internal fun PdfPageSurface(
    frame: PdfFrame, viewport: PdfViewport, page: Int, bookId: String, paged: Boolean,
    drawing: Boolean, marks: List<BookAnnotation>, filter: ColorFilter?, modifier: Modifier,
    onTurn: (Int) -> Unit, onTap: (Float) -> Unit, onMark: (BookAnnotation) -> Unit,
    onSelect: (BookAnnotation) -> Unit,
    path: String? = null, selecting: Boolean = false,
    onQuote: (BookAnnotation) -> Unit = {},
    selection: BookAnnotation? = null, onClearSelection: () -> Unit = {}
) {
    val context = LocalContext.current
    val latestQuote by rememberUpdatedState(onQuote)
    val textMarks = remember(marks, page) { marks.filter { it.chapterIndex == page && it.isPdfText } }
    var layer by remember(path, page) { mutableStateOf<PdfTextLayer?>(null) }
    val active = selection?.takeIf { it.chapterIndex == page }
    val activeBoxes by rememberUpdatedState(remember(layer, active) {
        active?.let { layer?.boxes(it) }.orEmpty()
    })
    val clearSelection by rememberUpdatedState(onClearSelection)
    val haptics = LocalHapticFeedback.current
    val radius = with(LocalDensity.current) { 16.dp.toPx() }
    var selectingDrag by remember(frame, page, selecting, drawing) { mutableStateOf<PdfRange?>(null) }
    var request by remember(frame, page, selecting, drawing) { mutableStateOf<PdfRange?>(null) }
    var pendingTap by remember(frame, page, selecting, drawing) { mutableStateOf<Offset?>(null) }
    val needText = textMarks.isNotEmpty() || selecting || active != null || selectingDrag != null || request != null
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
        val quote = text.select(bookId, page, range.start, range.end, range.wholeLine)
        if (quote != null) latestQuote(quote)
        else android.widget.Toast.makeText(context, if (text.glyphs.isEmpty()) "本页没有可选文字，可用手绘添加想法"
            else "请从文字上开始选择", android.widget.Toast.LENGTH_SHORT).show()
        request = null
    }
    val highlights by rememberUpdatedState(remember(textMarks, layer) {
        textMarks.map { mark -> PdfHighlight(mark, layer?.boxes(mark).orEmpty()) }
    })
    val bitmap = remember(frame) { frame.bitmap.asImageBitmap() }
    val latestTurn by rememberUpdatedState(onTurn)
    val latestTap by rememberUpdatedState(onTap)
    val latestMark by rememberUpdatedState(onMark)
    val latestSelect by rememberUpdatedState(onSelect)
    val lines by rememberUpdatedState(remember(marks, page) {
        marks.filter { it.chapterIndex == page }.mapNotNull { mark -> mark.pdfLine()?.let { mark to it } }
    })
    val hitTest by rememberUpdatedState<(Offset) -> BookAnnotation?> { tap ->
        viewport.markAt(tap, frame.crop, radius, highlights, lines)
    }
    val waitingForMarks by rememberUpdatedState(path != null && textMarks.isNotEmpty() && layer == null)
    // A tap on an annotated page may arrive before PDFBox finishes loading.
    // Resolve it once against the same frame, never against a different page.
    LaunchedEffect(pendingTap, layer) {
        val tap = pendingTap ?: return@LaunchedEffect
        if (layer == null) return@LaunchedEffect
        pendingTap = null
        val hit = hitTest(tap)
        if (hit != null) latestSelect(hit)
        else if (!drawing && !selecting && viewport.size.width > 0f) latestTap(tap.x / viewport.size.width)
    }
    val ids = remember(textMarks, lines) { (textMarks.map { it.id } + lines.map { it.first.id }).toSet() }
    var previous by remember(frame, page) { mutableStateOf(ids) }
    var fresh by remember(frame, page) { mutableStateOf(emptySet<String>()) }
    val sweep = remember { Animatable(1f) }
    LaunchedEffect(ids) {
        val added = ids - previous
        previous = ids
        fresh = emptySet()
        if (added.isNotEmpty()) {
            sweep.snapTo(0f)
            fresh = added
            sweep.animateTo(1f, tween(290))
            fresh = emptySet()
        }
    }
    var draft by remember(page, drawing, frame) { mutableStateOf<Pair<Offset, Offset>?>(null) }
    Canvas(modifier.clipToBounds().onSizeChanged {
        viewport.size = it.toSize()
        viewport.aspect = frame.aspect
    }.semantics {
        contentDescription = "PDF 第 ${page + 1} 页"
        stateDescription = "缩放 ${(viewport.scale * 100).roundToInt()}%"
    }.pointerInput(page, frame, viewport, paged, drawing, selecting, path, selection) {
        awaitEachGesture {
            val down = awaitFirstDown(false, PointerEventPass.Initial)
            pendingTap = null
            request = null
            var multi = false
            var dragging = false
            var moved = false
            var last = down.position
            val start = down.position
            val canSelect = !drawing && path != null && viewport.bounds.contains(start)
            val text = layer
            val boxes = activeBoxes
            var handleDelta = Offset.Zero
            if (active != null && boxes.isNotEmpty() && text != null) {
                val head = viewport.project(boxes.first().topLeft, frame.crop)
                val tail = viewport.project(boxes.last().bottomRight, frame.crop)
                val first = (start - head).getDistance()
                val lastDistance = (start - tail).getDistance()
                if (minOf(first, lastDistance) <= 28.dp.toPx()) {
                    val a = text.glyphs[active.startOffset].bounds.center
                    val b = text.glyphs[active.endOffset - 1].bounds.center
                    val range = if (first <= lastDistance) PdfRange(b, a, false) else PdfRange(a, b, false)
                    handleDelta = viewport.project(range.end, frame.crop) - start
                    selectingDrag = range
                }
            } else if (canSelect && selecting && selection == null) {
                val point = viewport.original(start, frame.crop)
                selectingDrag = PdfRange(point, point)
            }
            val pressedMark = if (selection == null) hitTest(start) else null
            if (selection != null || pressedMark != null || selecting || drawing) down.consume()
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
                    val range = selectingDrag
                    // One PDF glyph can be much narrower than Android's scroll threshold.
                    // After a handle/long press claims the gesture, track small corrections.
                    val slop = if (range != null) 2.dp.toPx() else viewConfiguration.touchSlop
                    if (move.getDistance() > slop) moved = true
                    if (range != null) {
                        dragging = true
                        if (moved) selectingDrag = range.copy(end = viewport.original(pos + handleDelta, frame.crop))
                    } else if (selection == null && !dragging && moved) {
                        dragging = drawing || viewport.scale > 1f || (paged && abs(move.x) > abs(move.y))
                    }
                    if (dragging && selectingDrag == null) {
                        if (drawing && viewport.bounds.contains(start)) {
                            draft = start to pos
                        } else if (viewport.scale > 1f) viewport.transform(1f, delta = pos - last)
                    }
                    last = pos
                }
                if (multi || dragging || selection != null || (!moved && (pressedMark != null || selecting || drawing)))
                    event.changes.forEach { it.consume() }
            } while (event.changes.any { it.pressed })
            val stroke = draft
            draft = null
            if (multi) return@awaitEachGesture
            val range = selectingDrag
            selectingDrag = null
            when {
                !moved && pressedMark != null -> latestSelect(pressedMark)
                range != null -> if (selection == null || moved) request = range
                selection != null -> clearSelection()
                dragging -> {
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
        }
    }.pointerInput(page, frame, viewport, drawing, selecting, path, selection) {
        detectTapGestures(
            onLongPress = if (path == null || drawing || selecting || selection != null) null else { point ->
                if (viewport.bounds.contains(point)) {
                    val origin = viewport.original(point, frame.crop)
                    selectingDrag = PdfRange(origin, origin)
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                }
            },
            onDoubleTap = { if (viewport.scale > 1f) viewport.reset() else viewport.transform(2.25f, it) },
            onTap = { tap ->
                if (!drawing && !selecting && selection == null) {
                    val hit = hitTest(tap)
                    if (hit != null) latestSelect(hit)
                    else if (waitingForMarks) pendingTap = tap
                    else latestTap(tap.x / size.width)
                }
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
            for ((mark, boxes) in highlights) {
                val tint = mark.color.color(filter != null)
                val progress = if (mark.id in fresh) sweep.value else 1f
                boxes.forEachIndexed { index, box ->
                    val fraction = (progress * boxes.size - index).coerceIn(0f, 1f)
                    if (fraction > 0f) {
                        val visible = box.copy(right = box.left + box.width * fraction)
                        if (mark.style == HighlightStyle.MARKER) paintBox(visible, tint)
                        else pdfStroke(viewport.project(visible.bottomLeft, frame.crop),
                            viewport.project(visible.bottomRight, frame.crop), tint, mark.style, viewport.scale)
                    }
                }
                if (mark.noteText.isNotBlank() && boxes.isNotEmpty()) {
                    drawCircle(tint, 3.5.dp.toPx() * progress, viewport.project(boxes.last().topRight, frame.crop))
                }
            }
            for ((mark, endpoints) in lines) {
                val a = viewport.project(endpoints.first, frame.crop)
                val b = viewport.project(endpoints.second, frame.crop)
                val progress = if (mark.id in fresh) sweep.value else 1f
                pdfStroke(a, a + (b - a) * progress, mark.color.color(filter != null), mark.style, viewport.scale)
            }
            val range = selectingDrag ?: request
            val text = layer
            val preview = if (range != null && text != null) {
                text.range(range.start, range.end, range.wholeLine)?.let(text::boxes).orEmpty()
            } else activeBoxes
            val ink = Color(0xFF317FBA)
            if (preview.isNotEmpty()) {
                preview.forEach { paintBox(it, ink) }
                fun handle(box: Rect, left: Boolean) {
                    val top = viewport.project(if (left) box.topLeft else box.topRight, frame.crop)
                    val bottom = viewport.project(if (left) box.bottomLeft else box.bottomRight, frame.crop)
                    drawLine(ink, top, bottom, 2.dp.toPx())
                    val point = if (left) top - Offset(0f, 4.dp.toPx()) else bottom + Offset(0f, 4.dp.toPx())
                    drawCircle(Color.White, 6.dp.toPx(), point)
                    drawCircle(ink, 5.dp.toPx(), point)
                }
                handle(preview.first(), true)
                handle(preview.last(), false)
            } else if (range != null) {
                val from = viewport.project(range.start, frame.crop)
                val to = viewport.project(range.end, frame.crop)
                drawLine(ink.copy(alpha = .45f), from, to, 8.dp.toPx(), StrokeCap.Round)
                drawCircle(ink, 5.dp.toPx(), to)
            }
            draft?.let { pdfStroke(it.first, it.second, HighlightColor.MAPLE.lightColor, HighlightStyle.UNDERLINE, viewport.scale) }
        }
    }
}
