package com.readingtogether.reader.reader

import android.graphics.Bitmap
import com.readingtogether.reader.reader.engine.PageLayoutEngine
import com.readingtogether.reader.reader.engine.PageSheetRenderer
import com.readingtogether.reader.reader.engine.ReaderTypographyConfig
import com.readingtogether.reader.reader.parser.EpubParser
import com.readingtogether.reader.reader.parser.LocalBookRepository
import com.readingtogether.reader.reader.parser.ReaderBlock
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class EpubArtworkTest {
    @Test fun linkedStylesResolveAgainstCssAndNeverReplaceProse() {
        val app = RuntimeEnvironment.getApplication()
        val source = File(app.cacheDir, "artwork.epub")
        ZipOutputStream(source.outputStream()).use { zip ->
            fun entry(path: String, text: String) {
                zip.putNextEntry(ZipEntry(path))
                zip.write(text.toByteArray())
                zip.closeEntry()
            }
            entry("META-INF/container.xml", """<container><rootfiles><rootfile full-path="book.opf"/></rootfiles></container>""")
            entry("book.opf", """<package><metadata/><manifest>
                <item id="s" href="css/layout.css" media-type="text/css"/>
                <item id="a" href="a.xhtml" media-type="application/xhtml+xml"/>
                <item id="b" href="b.xhtml" media-type="application/xhtml+xml"/>
                </manifest><spine><itemref idref="a"/><itemref idref="b"/></spine></package>""")
            entry("css/layout.css", """body.art { background-image:url('../img/a.jpg'); background-position: bottom center; background-size:cover }""")
            entry("img/a.jpg", "fixture")
            val head = """<html><head><link rel="stylesheet" href="css/layout.css"/></head><body class="art">"""
            entry("a.xhtml", head + """<h2 style="display:none">图页</h2><p>&#160;</p></body></html>""")
            entry("b.xhtml", head + "<h2>正文</h2><p>保留这些文字。</p></body></html>")
        }
        val chapters = EpubParser.parseDocument("artwork", source).getOrThrow().chapters
        assertEquals(2, chapters.size)
        assertEquals("img/a.jpg", chapters.first().plates.single().path)
        assertEquals(1f, chapters.first().plates.single().alignY)
        assertTrue(chapters.last().plates.isEmpty())
        assertTrue(chapters.last().blocks.any { it is ReaderBlock.Paragraph })
    }

    @Test fun localIllustratedBookReview() {
        val path = System.getenv("VRESO_ART_EPUB") ?: return
        val out = File(requireNotNull(System.getenv("VRESO_RENDER_DIR"))).apply { mkdirs() }
        val app = RuntimeEnvironment.getApplication()
        val repo = LocalBookRepository(app)
        val doc = EpubParser.parseDocument("review-art", File(path)).getOrThrow()
        val plates = doc.chapters.flatMap { it.plates }
        val banners = doc.chapters.filter { c -> c.blocks.any { it is ReaderBlock.ImageBlock && it.bleedRatio != null } }
        val report = File(out, "art-report.txt")
        report.writeText("chapters=${doc.chapters.size} toc=${doc.resolvedTocNodes().size} plates=${plates.size} columns=${plates.count { it.columns.isNotEmpty() }} banners=${banners.size}\n")
        val config = ReaderTypographyConfig()
        for (chapter in doc.chapters.filter { it.plates.isNotEmpty() } + banners.take(1)) {
            val pages = PageLayoutEngine.paginateChapter(doc.bookId, chapter, 632f, 1392f, 2f, 2f, config, app, 44f)
            for (page in pages.take(chapter.plates.size.coerceAtLeast(1))) {
                val images = page.images.associate { image ->
                    image.zipEntryPath to requireNotNull(runBlocking { repo.loadBookImage(path, image.zipEntryPath, null, 1080) })
                }
                val bitmap = PageSheetRenderer.renderPageToBitmap(720, 1584, 72f, 72f, 24f, 44f, page, doc.title,
                    0f, "1", "10:00", config, images, app, 2f, 2f)
                val key = "art-${chapter.index}-${page.pageIndexInChapter}"
                File(out, "$key.jpg").outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 90, it) }
                report.appendText("$key ${images.keys} lines=${page.lines.size}\n")
                bitmap.recycle()
            }
        }
        assertTrue(plates.isNotEmpty())
    }
}
