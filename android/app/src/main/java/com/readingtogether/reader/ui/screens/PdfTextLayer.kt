package com.readingtogether.reader.ui.screens

import android.content.Context
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import com.readingtogether.reader.data.BookAnnotation
import com.readingtogether.reader.data.HighlightStyle
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPageTree
import com.tom_roush.pdfbox.text.PDFTextStripper
import com.tom_roush.pdfbox.text.TextPosition
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID
import kotlin.math.abs

private const val PDF_TEXT = "pdf-text-v1-"
internal val BookAnnotation.isPdfText get() = id.startsWith(PDF_TEXT) && isAnchored

/** Ordered glyphs in uncropped page coordinates. Offsets index this layer, end exclusive. */
internal data class PdfGlyph(val text: String, val bounds: Rect, val line: Int)
internal class PdfTextLayer(val glyphs: List<PdfGlyph>) {
    private fun nearest(point: Offset) = glyphs.indices.minByOrNull {
        val box = glyphs[it].bounds
        val dx = point.x - point.x.coerceIn(box.left, box.right)
        val dy = point.y - box.center.y
        dx * dx + 4 * dy * dy
    }

    private fun quote(from: Int, end: Int) = buildString {
        for (index in from until end) {
            val glyph = glyphs[index]
            if (index > from && glyph.line != glyphs[index - 1].line) append('\n')
            append(glyph.text)
        }
    }.trim()

    fun range(start: Offset, end: Offset, wholeLine: Boolean = true): IntRange? {
        val a = nearest(start) ?: return null
        val b = nearest(end) ?: return null
        val box = glyphs[a].bounds
        if (abs(box.center.y - start.y) > maxOf(.025f, box.height) ||
            start.x !in (box.left - .05f)..(box.right + .05f)) return null
        var first = minOf(a, b)
        var last = maxOf(a, b)
        if (a == b && wholeLine) {
            while (first > 0 && glyphs[first - 1].line == glyphs[a].line) first--
            while (last < glyphs.lastIndex && glyphs[last + 1].line == glyphs[a].line) last++
        }
        return first..last
    }

    fun select(bookId: String, page: Int, start: Offset, end: Offset, wholeLine: Boolean = true): BookAnnotation? {
        val span = range(start, end, wholeLine) ?: return null
        val text = quote(span.first, span.last + 1)
        if (text.isBlank()) return null
        return BookAnnotation(PDF_TEXT + UUID.randomUUID(), bookId, page, "第 ${page + 1} 页",
            span.first, span.last + 1, text, style = HighlightStyle.MARKER)
    }

    fun boxes(mark: BookAnnotation): List<Rect> {
        if (!mark.isPdfText || mark.endOffset > glyphs.size ||
            mark.quoteText != quote(mark.startOffset, mark.endOffset)) return emptyList()
        return boxes(mark.startOffset until mark.endOffset)
    }

    fun boxes(span: IntRange): List<Rect> = buildList {
        var rowStart = span.first
        var box = glyphs[rowStart].bounds
        for (i in (rowStart + 1)..span.last) {
            val next = glyphs[i]
            box = if (next.line == glyphs[rowStart].line) {
                Rect(minOf(box.left, next.bounds.left), minOf(box.top, next.bounds.top),
                    maxOf(box.right, next.bounds.right), maxOf(box.bottom, next.bounds.bottom))
            } else {
                add(box)
                rowStart = i
                next.bounds
            }
        }
        add(box)
    }
}

// Bound peak font/scratch usage on continuous pages. No document opens on first paint.
private val extraction = Mutex()
internal suspend fun readPdfText(context: Context, path: String, pageIndex: Int): PdfTextLayer =
    withContext(Dispatchers.IO) {
        extraction.withLock {
            PDFBoxResourceLoader.init(context.applicationContext)
            val memory = MemoryUsageSetting.setupMixed(8L shl 20, 96L shl 20).setTempDir(context.cacheDir)
            PDDocument.load(File(path), memory).use { document ->
                val target = document.getPage(pageIndex)
                val rotated = target.rotation % 180 != 0
                val width = if (rotated) target.cropBox.height else target.cropBox.width
                val height = if (rotated) target.cropBox.width else target.cropBox.height
                require(width > 0 && height > 0)
                val glyphs = ArrayList<PdfGlyph>()
                val stripper = object : PDFTextStripper() {
                    var row = 0
                    var space = false
                    // Bypass the default full page-tree walk.
                    override fun processPages(pages: PDPageTree) = processPage(target)
                    override fun writeLineSeparator() { row++; space = false }
                    override fun writeWordSeparator() { space = true }
                    override fun writeString(text: String, positions: MutableList<TextPosition>) {
                        for (pos in positions) {
                            val value = pos.unicode?.takeIf { it.isNotBlank() } ?: continue
                            val x = pos.x / width
                            val y = pos.y / height
                            val w = pos.widthDirAdj / width
                            val h = pos.heightDir / height
                            if (x !in 0f..1f || y !in 0f..1f || w !in 0f..1f || h !in 0f..1f) continue
                            glyphs.add(PdfGlyph(if (space) " $value" else value, Rect(x, y - h, x + w, y + .2f * h), row))
                            space = false
                        }
                    }
                }
                stripper.startPage = 0
                stripper.sortByPosition = true
                stripper.getText(document)
                PdfTextLayer(glyphs)
            }
        }
    }
