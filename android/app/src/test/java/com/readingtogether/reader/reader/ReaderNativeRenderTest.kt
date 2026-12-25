package com.readingtogether.reader.reader

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import com.readingtogether.reader.reader.engine.LineKind
import com.readingtogether.reader.reader.engine.CurlLightingGradient
import com.readingtogether.reader.ui.screens.trimReaderImageCache
import com.readingtogether.reader.reader.engine.PageLayoutEngine
import com.readingtogether.reader.reader.engine.PageSheetRenderer
import com.readingtogether.reader.reader.engine.ReaderTypographyConfig
import com.readingtogether.reader.reader.parser.EpubParser
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.annotation.LooperMode
import java.io.File
import java.util.concurrent.CancellationException
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.math.abs
import kotlin.math.roundToInt

/** Independently exercise the native Canvas bitmap renderer, not just a mocked page view. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
class ReaderNativeRenderTest {
    @Test fun illustrationCacheDropsOlderUnneededImagesWithoutRecyclingActiveCanvases() {
        val old = Bitmap.createBitmap(32, 32, Bitmap.Config.ARGB_8888)
        val adjacent = Bitmap.createBitmap(32, 32, Bitmap.Config.ARGB_8888)
        val current = Bitmap.createBitmap(32, 32, Bitmap.Config.ARGB_8888)
        try {
            val images = linkedMapOf("old" to old, "adjacent" to adjacent, "current" to current)
            assertTrue(trimReaderImageCache(images, setOf("current", "adjacent"), current.allocationByteCount.toLong() * 2))
            assertEquals(setOf("current", "adjacent"), images.keys)
            assertFalse("A renderer can still hold an evicted bitmap", old.isRecycled)
            assertFalse(trimReaderImageCache(images, setOf("current", "adjacent"), 0L))
            assertFalse(current.isRecycled)
            assertFalse(adjacent.isRecycled)
        } finally {
            old.recycle(); adjacent.recycle(); current.recycle()
        }
    }

    @Test fun cachedCurlLightingMatchesTheOriginalNativeGradientPixels() {
        val width = 128
        val height = 192
        val lighting = CurlLightingGradient()
        // Opposite diagonals, a thin fold, and a near-vertical fold. Keep one
        // lighting object across all of them to assert no stale transform or alpha.
        val positions = listOf(
            floatArrayOf(53f, 48f, 98f, 100f),
            floatArrayOf(111f, 140f, 17f, 70f),
            floatArrayOf(42f, 95f, 48f, 106f),
            floatArrayOf(80f, 20f, 82f, 170f)
        )
        for (dark in listOf(false, true)) for (fade in listOf(.15f, .51f, 1f)) for (segment in positions) {
            val old = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            val actual = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            try {
                val base = if (dark) Color.rgb(31, 33, 38) else Color.rgb(243, 239, 230)
                val a = Canvas(old)
                val b = Canvas(actual)
                a.drawColor(base); b.drawColor(base)
                val (x0, y0, x1, y1) = segment
                val alpha = ((if (dark) .56f else .28f) * fade * 255f).roundToInt().coerceIn(0, 200)
                // This is the original unnormalized native LinearGradient formulation
                // from PageCurlRenderer, including its per-frame alpha rounding.
                val castReference = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = LinearGradient(x0, y0, x1, y1, intArrayOf(
                        Color.argb(alpha, 0, 0, 0),
                        Color.argb((alpha * .42f).roundToInt(), 0, 0, 0),
                        Color.TRANSPARENT), floatArrayOf(0f, .36f, 1f), Shader.TileMode.CLAMP)
                }
                val sheenReference = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    val shade = ((if (dark) .42f else .20f) * fade * 255f).roundToInt().coerceIn(0, 180)
                    val shine = ((if (dark) .14f else .44f) * fade * 255f).roundToInt().coerceIn(0, 160)
                    val edge = ((if (dark) .22f else .10f) * fade * 255f).roundToInt().coerceIn(0, 120)
                    shader = LinearGradient(x1, y1, x0, y0, intArrayOf(
                        Color.argb(shade, 0, 0, 0), Color.argb(shine, 255, 252, 246),
                        Color.TRANSPARENT, Color.argb(edge, 0, 0, 0)),
                        floatArrayOf(0f, .18f, .56f, 1f), Shader.TileMode.CLAMP)
                }
                // A fold occupies a clipped portion; neither transform may change
                // its existing clip, or paint beyond the original page.
                a.clipRect(9f, 13f, 120f, 180f); b.clipRect(9f, 13f, 120f, 180f)
                a.drawRect(0f, 0f, width.toFloat(), height.toFloat(), castReference)
                a.drawRect(0f, 0f, width.toFloat(), height.toFloat(), sheenReference)
                val saved = b.saveCount
                lighting.drawCast(b, width.toFloat(), height.toFloat(), x0, y0, x1, y1, alpha)
                lighting.drawSheen(b, width.toFloat(), height.toFloat(), x1, y1, x0, y0, dark, fade)
                assertEquals("Each reused gradient restores the native canvas transform", saved, b.saveCount)
                var maxDelta = 0
                val actualColors = HashSet<Int>()
                for (y in 0 until height) for (x in 0 until width) {
                    val expected = old.getPixel(x, y)
                    val observed = actual.getPixel(x, y)
                    actualColors += observed
                    maxDelta = maxOf(maxDelta, abs(Color.red(expected) - Color.red(observed)),
                        abs(Color.green(expected) - Color.green(observed)),
                        abs(Color.blue(expected) - Color.blue(observed)))
                }
                assertTrue("Curl lighting must retain its geometry/colors, max 8-bit channel rounding delta=$maxDelta", maxDelta <= 3)
                assertTrue("The real gradient may not collapse to a flat overlay", actualColors.size > 5)
                assertEquals(base, actual.getPixel(2, 2))
            } finally {
                old.recycle(); actual.recycle()
            }
        }
    }

    @Test fun importedEpubPaginatesAndRendersActualInkAtVivoViewport() {
        val context = RuntimeEnvironment.getApplication()
        val source = File.createTempFile("native_reader_", ".epub", context.cacheDir)
        try {
            ZipOutputStream(source.outputStream()).use { zip ->
                fun entry(name: String, text: String) {
                    zip.putNextEntry(ZipEntry(name)); zip.write(text.toByteArray()); zip.closeEntry()
                }
                entry("mimetype", "application/epub+zip")
                entry("META-INF/container.xml", """<container><rootfiles><rootfile full-path="content.opf"/></rootfiles></container>""")
                entry("content.opf", """<package xmlns="http://www.idpf.org/2007/opf"><metadata xmlns:dc="http://purl.org/dc/elements/1.1/"><dc:title>Native EPUB</dc:title></metadata><manifest><item id="one" href="one.xhtml" media-type="application/xhtml+xml"/></manifest><spine><itemref idref="one"/></spine></package>""")
                entry("one.xhtml", "<html><body><h1>Reading test</h1><blockquote><p>引言：书页的灯。</p></blockquote>" +
                    (1..45).joinToString("") { "<p>纸上有字，也有光。A book is open, paragraph $it.</p>" } + "</body></html>")
            }
            val doc = EpubParser.parseDocument(source.name, source).getOrThrow()
            val chapter = doc.chapters.first()
            val config = ReaderTypographyConfig()
            var cancellationChecks = 0
            try {
                PageLayoutEngine.paginateChapter(doc.bookId, chapter, 936f, 1900f, 3f, 3f, config, context, 72f,
                    checkCancelled = { if (++cancellationChecks >= 5) throw CancellationException("superseded") })
                fail("A superseded native layout must abort before publication")
            } catch (expected: CancellationException) {
                assertEquals(5, cancellationChecks)
            }
            assertNull(PageLayoutEngine.getCachedPages(doc.bookId, chapter.index, 936f, 1900f, config))
            val pages = PageLayoutEngine.paginateChapter(doc.bookId, chapter, 936f, 1900f, 3f, 3f, config, context, 72f)
            assertTrue("Actual text must paginate to multiple pages", pages.size > 1)
            val estimatedBytes = PageLayoutEngine.retainedLayoutBytes(pages)
            assertTrue("Glyph coordinate arrays and text must contribute to retained-byte estimate",
                estimatedBytes >= pages.sumOf { page -> page.lines.sumOf { 4L * it.charXs.size + 4L * it.charAdvances.size + 2L * it.text.length } })
            assertSame(pages, PageLayoutEngine.getCachedPages(doc.bookId, chapter.index, 936f, 1900f, config))
            val first = pages.first()
            assertTrue(first.lines.isNotEmpty())
            assertTrue("The configured citation font must still lay out quote blocks", first.lines.any { it.kind == LineKind.QUOTE })
            assertTrue(first.endCharOffset > first.startCharOffset)
            val bitmap: Bitmap = PageSheetRenderer.renderPageToBitmap(1080, 2200, 102f, 84f, 42f, 72f,
                first, doc.title, 10f, "1 /${pages.size}", "12:00", config, emptyMap(), context, 3f, 3f)
            try {
                assertEquals(1080, bitmap.width)
                assertEquals(2200, bitmap.height)
                // Sample interior pixels, excluding header/footer and decorative title bar.
                var inkPixels = 0
                for (y in 200 until 1800 step 7) {
                    for (x in 120 until 950 step 7) {
                        val pixel = bitmap.getPixel(x, y)
                        if (android.graphics.Color.red(pixel) < 130 &&
                            android.graphics.Color.green(pixel) < 130 &&
                            android.graphics.Color.blue(pixel) < 130) inkPixels++
                    }
                }
                assertTrue("Page bitmap must contain actual dark glyph pixels, not a blank surface", inkPixels > 25)
            } finally { bitmap.recycle() }
            PageLayoutEngine.clearCache()
            assertNull(PageLayoutEngine.getCachedPages(doc.bookId, chapter.index, 936f, 1900f, config))
        } finally {
            PageLayoutEngine.clearCache()
            source.delete()
        }
    }
}
