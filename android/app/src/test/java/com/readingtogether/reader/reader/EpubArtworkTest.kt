package com.readingtogether.reader.reader

import android.graphics.Bitmap
import com.readingtogether.reader.reader.engine.PageLayoutEngine
import com.readingtogether.reader.reader.engine.PageSheetRenderer
import com.readingtogether.reader.reader.engine.ReaderTypographyConfig
import com.readingtogether.reader.reader.parser.EpubParser
import com.readingtogether.reader.reader.parser.BookLocation
import com.readingtogether.reader.reader.parser.canonicalPlainText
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

    private fun linkedBook(vararg files: Pair<String, String>) = run {
        val source = File(RuntimeEnvironment.getApplication().cacheDir, "navigation.epub")
        ZipOutputStream(source.outputStream()).use { z ->
            fun entry(name: String, text: String) {
                z.putNextEntry(ZipEntry(name))
                z.write(text.toByteArray())
                z.closeEntry()
            }
            entry("META-INF/container.xml", """<container><rootfiles><rootfile full-path="OPS/book.opf"/></rootfiles></container>""")
            val manifest = files.mapIndexed { i, f ->
                val props = if (f.first == "nav.xhtml") "nav" else ""
                """<item id="i$i" href="${f.first}" media-type="application/xhtml+xml" properties="$props"/>"""
            }.joinToString("")
            val spine = files.indices.joinToString("") { """<itemref idref="i$it"/>""" }
            entry("OPS/book.opf", "<package><metadata/><manifest>$manifest</manifest><spine>$spine</spine></package>")
            files.forEach { (name, html) -> entry("OPS/$name", "<html><body>$html</body></html>") }
        }
        EpubParser.parseDocument("linked", source).getOrThrow()
    }

    @Test fun linksUseExactVisibleOffsetsAcrossFilesImagesAndNestedContainers() {
        val doc = linkedBook(
            "Text/a.xhtml" to """<h1>第一章</h1><p>  前言<a id="ref" href="../b+1.xhtml#%E7%AB%A0"><b>去阅读</b>第二节</a>。</p>
                <a href="../b+1.xhtml#章"><img src="index.jpg"/></a>
                <p><a href="missing.xhtml">失效</a><a href="../b+1.xhtml#missing">回退</a>
                <a href="https://example.org">外部</a><a href="javascript:void(0)">脚本</a></p>""",
            "b+1.xhtml" to """<section><p>前置正文</p><div><p>😀春日<a name="章"></a>目标位置<a href="Text/a.xhtml#ref">返回</a></p></div></section>"""
        )
        val (a, b) = doc.chapters
        val text = a.canonicalPlainText()
        assertEquals(4, a.links.size)
        val target = BookLocation(1, b.canonicalPlainText().indexOf("目标位置"))
        val link = a.links.first()
        assertEquals("去阅读第二节", text.substring(link.start, link.end))
        assertEquals(target, link.destination)
        assertEquals(target, a.links[1].destination)
        assertNull(a.links[2].destination)
        assertTrue(a.links[3].missingAnchor)
        assertEquals(BookLocation(1, 0), a.links[3].destination)
        assertEquals(BookLocation(0, link.start), b.links.single().destination)
        val app = RuntimeEnvironment.getApplication()
        for (width in listOf(150f, 630f)) {
            val pages = PageLayoutEngine.paginateChapter(doc.bookId, a, width, 900f, 2f, 2f, ReaderTypographyConfig(), app, 44f)
            val regions = pages.flatMap { it.linkRegions }
            assertTrue(regions.any { !it.underline && it.link.destination == target })
            assertTrue(regions.any { it.underline && it.link.destination == target })
            assertTrue(regions.all { it.rect.width() > 0 && it.rect.height() > 0 })
        }
    }

    @Test fun navLinksToSameParagraphAndStandaloneContentsRemainNavigable() {
        val doc = linkedBook(
            "nav.xhtml" to """<nav epub:type="toc"><ol><li><a href="story.xhtml#a">一</a></li>
                <li><a href="story.xhtml#b">二</a></li></ol></nav>""",
            "story.xhtml" to """<h1>正文</h1><p>开始<span id="a">甲</span>之间<span id="b">乙</span></p>
                <p><a href="nav.xhtml">目录</a></p>"""
        )
        val ch = doc.chapters.single()
        assertTrue(ch.links.single().opensContents)
        assertEquals(listOf("一", "二"), doc.tocNodes.map { it.title })
        assertEquals(listOf("甲", "乙").map { ch.canonicalPlainText().indexOf(it) }, doc.tocNodes.map { it.charOffset })
        assertEquals(doc.tocNodes, doc.originalContents)
    }

    @Test fun denseHtmlDirectoryIsRetainedWithoutShiftingTheFirstChapter() {
        val directory = (1..6).joinToString("") { """<li><a href="body.xhtml#s$it">条目$it</a></li>""" }
        val sections = (1..6).joinToString("") { """<p id="s$it">第${it}段落</p>""" }
        // Short labels are below the legacy 72% link-density cutoff and stay in the reading flow.
        val inline = linkedBook("toc.xhtml" to "<h1>目录</h1><ol>$directory</ol>",
            "body.xhtml" to "<h1>第一章</h1>$sections")
        assertEquals(2, inline.chapters.size)
        assertEquals(6, inline.chapters.first().links.size)
        assertTrue(inline.chapters.first().links.all { it.destination?.chapterIndex == 1 })
        val dense = directory.replace("条目", "江南春日的第一封来信")
        val doc = linkedBook("toc.xhtml" to "<h1>目录</h1><ol>$dense</ol>",
            "body.xhtml" to "<h1>第一章</h1>$sections")
        assertEquals(1, doc.chapters.size)
        assertEquals(6, doc.originalContents.size)
        assertEquals(doc.chapters.single().canonicalPlainText().indexOf("第6段落"), doc.originalContents.last().charOffset)
    }

    @Test fun singleFileNavUsesLocalFragmentWithoutDroppingTheStory() {
        val doc = linkedBook("nav.xhtml" to """<nav epub:type="toc"><ol><li><a href="#notes">作者后记</a></li></ol></nav>
            <p>这里是正文。</p><p id="notes">后记内容</p>""")
        val chapter = doc.chapters.single()
        val offset = chapter.canonicalPlainText().indexOf("后记内容")
        assertTrue(offset > 0)
        assertEquals(offset, doc.tocNodes.single().charOffset)
        assertEquals(BookLocation(0, offset), chapter.links.single().destination)
    }

    @Test fun reciprocalEndnotesAndSplitFileContentsKeepBothDirections() {
        val doc = linkedBook(
            "nav.xhtml" to """<nav epub:type="toc"><ol><li><a href="body.xhtml#one">第一章</a></li>
                <li><a href="body.xhtml#two">第二章</a></li><li><a href="end.xhtml">尾注</a></li></ol></nav>""",
            "body.xhtml" to """<h1 id="one">第一章</h1><p><a href="#two">下一章</a></p>
                <h1 id="two">第二章</h1><p>正文<sup><a id="ref" epub:type="noteref" href="end.xhtml#n">1</a></sup></p>""",
            "end.xhtml" to """<h1>尾注</h1><aside epub:type="endnote" id="n"><p>注释内容<a role="doc-backlink" href="body.xhtml#ref">回原文</a></p></aside>"""
        )
        assertEquals(3, doc.chapters.size)
        val (first, second, notes) = doc.chapters
        assertEquals(BookLocation(1, 0), first.links.single().destination)
        assertEquals(second.toString(), BookLocation(2, 2), second.links.singleOrNull()?.destination)
        assertEquals(BookLocation(1, second.canonicalPlainText().indexOf("1")), notes.links.single().destination)
    }

    @Test fun generatedTocUsesRealHeadingsAndNumberedSectionsWithoutChangingChapterIds() {
        val doc = linkedBook("a.xhtml" to """<h1>春日</h1><p>江南</p><h2>山间</h2><p>第二节 水乡</p><p>一行正文</p>""")
        assertEquals(1, doc.chapters.size)
        assertEquals(listOf("春日", "山间", "第二节 水乡"), doc.tocNodes.map { it.title })
        assertEquals(listOf(0, 4, 6), doc.tocNodes.map { it.charOffset })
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
