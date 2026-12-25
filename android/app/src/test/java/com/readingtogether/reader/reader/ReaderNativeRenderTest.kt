package com.readingtogether.reader.reader

import android.graphics.Bitmap
import com.readingtogether.reader.reader.engine.LineKind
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
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** Independently exercise the native Canvas bitmap renderer, not just a mocked page view. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
class ReaderNativeRenderTest {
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
