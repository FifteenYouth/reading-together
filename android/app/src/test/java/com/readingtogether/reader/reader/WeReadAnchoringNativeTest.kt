package com.readingtogether.reader.reader

import com.readingtogether.reader.data.AnnotationRepository
import com.readingtogether.reader.data.BookAnnotation
import com.readingtogether.reader.data.HighlightPreferences
import com.readingtogether.reader.data.HighlightStyle
import com.readingtogether.reader.data.WeReadBookmarkItem
import com.readingtogether.reader.data.WeReadThoughtItem
import com.readingtogether.reader.reader.engine.PageLayoutEngine
import com.readingtogether.reader.reader.engine.ReaderTypographyConfig
import com.readingtogether.reader.reader.parser.EpubParser
import com.readingtogether.reader.reader.parser.ReaderDocument
import com.readingtogether.reader.reader.parser.canonicalPlainText
import com.readingtogether.reader.reader.sync.WeReadAnchoringEngine
import kotlinx.coroutines.runBlocking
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

/** Synthetic original text only; actual EPUB parsing, native glyph layout, SQLite round trip. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
class WeReadAnchoringNativeTest {
    private val time = 1_700_000_000_000L

    @Test fun importedChineseHighlightHasARealNativeSpanAndUnlocatedContentIsNeverLost() = runBlocking {
        val app = RuntimeEnvironment.getApplication()
        val localId = "local-synthetic-anchoring"
        val source = File.createTempFile("weread_synthetic_", ".epub", app.cacheDir)
        val exactQuote = "微光停在窗前，雨声不绝。🙂"
        try {
            ZipOutputStream(source.outputStream()).use { zip ->
                fun entry(path: String, text: String) {
                    zip.putNextEntry(ZipEntry(path)); zip.write(text.toByteArray()); zip.closeEntry()
                }
                entry("mimetype", "application/epub+zip")
                entry("META-INF/container.xml", """<container><rootfiles><rootfile full-path="content.opf"/></rootfiles></container>""")
                entry("content.opf", """<package xmlns="http://www.idpf.org/2007/opf"><metadata xmlns:dc="http://purl.org/dc/elements/1.1/"><dc:title>雨夜测试</dc:title><dc:creator>虚构作者</dc:creator></metadata><manifest><item id="one" href="one.xhtml" media-type="application/xhtml+xml"/><item id="two" href="two.xhtml" media-type="application/xhtml+xml"/></manifest><spine><itemref idref="one"/><itemref idref="two"/></spine></package>""")
                entry("one.xhtml", "<html><body><h1>第一章</h1><p>第一处重复段落：$exactQuote</p></body></html>")
                entry("two.xhtml", "<html><body><h1>第二章</h1><p>页首独立序言。$exactQuote 另有雾色留在桌角。</p><p>后来的句子仍未完成。</p></body></html>")
            }
            val doc = EpubParser.parseDocument(localId, source).getOrThrow()
            val chapter = doc.chapters.single { it.title.contains("第二章") }
            val canonical = chapter.canonicalPlainText()
            val bookmark = WeReadBookmarkItem("underline-1", 92L, "第2章",
                "“微光 停在窗前,雨声不绝。🙂”", "100-132", time)
            val attached = WeReadThoughtItem("thought-attached", "我记下这一刻", exactQuote,
                "100-132", 92L, "第2章", time + 1000)
            val noOriginal = WeReadThoughtItem("book-review", "后来的句子仍未完成。", null,
                null, null, null, time + 2000)
            // Valid records from a different edition still count as imported
            // notes; a failed location must not turn an import into zero.
            val unmatched = WeReadBookmarkItem("underline-unmatched", 47L, "其他版本章节",
                "夜空中陌生的蓝色火花和远方的港口", "200-220", time + 3000)
            val summary = WeReadAnchoringEngine.anchorNotesToDocument(localId, doc,
                listOf(bookmark, unmatched), listOf(attached, noOriginal), HighlightPreferences(HighlightStyle.MARKER))
            assertTrue(summary.annotations.all { it.style == HighlightStyle.MARKER })
            assertEquals(1, summary.anchoredCount)
            assertEquals(2, summary.unmatchedCount)
            assertEquals(3, summary.annotations.size)
            val anchor = summary.annotations.single(BookAnnotation::isAnchored)
            assertEquals(chapter.index, anchor.chapterIndex)
            assertEquals(canonical.indexOf(exactQuote), anchor.startOffset)
            assertEquals(anchor.startOffset + exactQuote.length, anchor.endOffset)
            assertEquals(exactQuote, canonical.substring(anchor.startOffset, anchor.endOffset))
            assertEquals(exactQuote, anchor.quoteText)
            assertEquals(attached.content, anchor.noteText)
            assertEquals("wr_${localId}_bm_${bookmark.bookmarkId}", anchor.id)
            assertTrue(anchor.isFromWeRead)

            val review = summary.annotations.single { it.id.endsWith("rv_book-review") }
            assertFalse("Review text matching a paragraph is still not a provider quotation", review.isAnchored)
            assertEquals(-1, review.startOffset); assertEquals(-1, review.endOffset)
            assertEquals("", review.quoteText)
            assertEquals(noOriginal.content, review.noteText)
            val otherEdition = summary.annotations.single { it.id.endsWith("bm_underline-unmatched") }
            assertFalse(otherEdition.isAnchored)
            assertEquals(unmatched.markText, otherEdition.quoteText)

            val pages = PageLayoutEngine.paginateChapter(localId, chapter, 890f, 1350f, 3f, 3f,
                ReaderTypographyConfig(letterSpacingEm = .10f), app, 60f)
            val page = pages[PageLayoutEngine.pageForAnchor(pages, anchor.startOffset)]
            val rects = PageLayoutEngine.computeRangeRects(page, anchor.startOffset, anchor.endOffset)
            assertTrue("Actual UTF-16 range maps onto real rendered glyph rectangles", rects.isNotEmpty())
            assertTrue(rects.all { it.rect.width() > 0f && it.rect.height() > 0f })

            val repo = AnnotationRepository(app)
            val local = BookAnnotation("my-local-note", localId, chapter.index, chapter.title,
                anchor.startOffset, anchor.endOffset, exactQuote, "本机原有笔记", source = "LOCAL")
            repo.upsertAnnotation(local)
            repo.replaceWeReadAnnotationsForBook(localId, summary.annotations)
            val reopened = AnnotationRepository(app).getAnnotationsForBook(localId)
            assertEquals(4, reopened.size)
            assertEquals(3, reopened.count { it.isFromWeRead })
            assertEquals(local, reopened.single { it.id == local.id })
            assertEquals(anchor, reopened.single { it.id == anchor.id })
            assertEquals(review, reopened.single { it.id == review.id })

            val withoutBody = WeReadAnchoringEngine.anchorNotesToDocument(localId,
                ReaderDocument(localId, "雨夜测试", "虚构作者", emptyList()),
                listOf(bookmark, unmatched), listOf(attached, noOriginal))
            assertEquals(0, withoutBody.anchoredCount)
            assertEquals(3, withoutBody.unmatchedCount)
            assertEquals(summary.annotations.map { it.id }.toSet(), withoutBody.annotations.map { it.id }.toSet())
            assertEquals(attached.content, withoutBody.annotations.single { it.id == anchor.id }.noteText)
        } finally {
            source.delete()
            PageLayoutEngine.clearCache()
        }
    }

    @Test fun partialAndCompleteMergeKeepStableIdentitiesAndNeverMergeUnverifiedLocations() {
        val bookmark = WeReadBookmarkItem("same", 12L, "第一章", "静室的雨声", "10-16", time)
        val attached = WeReadThoughtItem("linked", "精确对应的想法", "静室的雨声", "10-16", 12L,
            "第一章", time + 1000)
        val second = attached.copy(reviewId = "another", content = "第二个真实想法", createTime = time + 2000)
        val unknownA = WeReadBookmarkItem("unknown", null, null, "薄雾弥漫", "10-16", time)
        val unknownB = WeReadThoughtItem("unknown", "不相关的评论", "海港灯火", "10-16", null, null, time)
        val otherLocation = bookmark.copy(bookmarkId = "other", range = "99-105")
        val opaqueA = bookmark.copy(bookmarkId = "opaque/one", range = "110-116", markText = "两处不同记录")
        val opaqueB = opaqueA.copy(bookmarkId = "opaque:one", range = "118-124")
        val bookmarks = listOf(bookmark, unknownA, otherLocation, opaqueA, opaqueB)
        val thoughts = listOf(attached, second, unknownB)
        val doc = ReaderDocument("fixture", "测试", "作者", emptyList())
        fun merge(b: List<WeReadBookmarkItem>, t: List<WeReadThoughtItem>) =
            WeReadAnchoringEngine.anchorNotesToDocument(doc.bookId, doc, b, t).annotations.associateBy { it.id }
        val bookmarkOnly = merge(bookmarks, emptyList())
        val thoughtOnly = merge(emptyList(), thoughts)
        val complete = merge(bookmarks, thoughts.reversed())
        assertEquals(5, bookmarkOnly.size)
        assertEquals(3, thoughtOnly.size)
        assertEquals(7, complete.size) // one verified attachment, all other records retained.
        assertEquals("精确对应的想法", complete.getValue("wr_fixture_bm_same").noteText)
        assertTrue(bookmarkOnly.getValue("wr_fixture_bm_same").noteText.isEmpty())
        assertTrue("Independent partial thought ID is replaced only on a verified complete snapshot",
            "wr_fixture_rv_linked" in thoughtOnly && "wr_fixture_rv_linked" !in complete)
        assertEquals("第二个真实想法", complete.getValue("wr_fixture_rv_another").noteText)
        assertEquals("不相关的评论", complete.getValue("wr_fixture_rv_unknown").noteText)
        assertTrue(complete.getValue("wr_fixture_bm_unknown").noteText.isEmpty())
        assertTrue(complete.getValue("wr_fixture_bm_other").noteText.isEmpty())
        val opaque = complete.values.filter { it.quoteText == "两处不同记录" }
        assertEquals("Equivalent sanitized opaque IDs must never overwrite each other", 2, opaque.size)
        assertNotEquals(opaque[0].id, opaque[1].id)
        val repeated = merge(bookmarks.reversed(), thoughts)
        assertEquals(complete.mapValues { it.value.noteText }, repeated.mapValues { it.value.noteText })
    }
}
