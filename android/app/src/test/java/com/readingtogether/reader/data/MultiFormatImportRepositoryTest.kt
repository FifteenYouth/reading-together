package com.readingtogether.reader.data

import android.app.Application
import android.net.Uri
import com.readingtogether.reader.reader.engine.LineKind
import com.readingtogether.reader.reader.engine.PageLayoutEngine
import com.readingtogether.reader.reader.engine.ReaderTypographyConfig
import com.readingtogether.reader.reader.parser.DocumentRenderMode
import com.readingtogether.reader.reader.parser.LocalBookRepository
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
import java.util.Base64
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
class MultiFormatImportRepositoryTest {

    private val app: Application get() = RuntimeEnvironment.getApplication()
    private val tinyPng: ByteArray = Base64.getDecoder().decode(
        "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mNk+A8AAQUBAScY42YAAAAASUVORK5CYII="
    )

    @Test
    fun repositoryImportsPersistsDeduplicatesAndPaginatesMarkdownAndComic() = runBlocking {
        val repo = LocalBookRepository(app)

        // 1. Markdown 导入、去重与排版验证
        val mdFile = File(app.cacheDir, "tech_guide.md").apply {
            writeText(
                """
                ---
                title: 排版指南
                author: 研发组
                ---

                # 第一章 概述

                这是 Markdown 正文段落，用来验证引擎分页与代码卡片排版。

                ### 小节标题

                - 列表项目一
                - 列表项目二

                ```kotlin
                val answer = 42
                ```
                """.trimIndent(),
                Charsets.UTF_8
            )
        }
        val mdBook = repo.importPrivateFromUri(Uri.fromFile(mdFile), emptyList()).getOrThrow()
        assertEquals("MD", mdBook.format)
        assertEquals("排版指南", mdBook.title)
        assertEquals("研发组", mdBook.author)

        // 同内容改名去重
        val mdCopy = File(app.cacheDir, "renamed_copy.md").apply { mdFile.copyTo(this, overwrite = true) }
        val deduped = repo.importPrivateFromUri(Uri.fromFile(mdCopy), listOf(mdBook)).getOrThrow()
        assertEquals(mdBook.id, deduped.id)

        val mdDoc = repo.loadDocument(mdBook)
        assertEquals(DocumentRenderMode.FLOW, mdDoc.renderMode)
        val pages = PageLayoutEngine.paginateChapter(
            bookId = mdDoc.bookId,
            chapter = mdDoc.chapters.first(),
            contentWidthPx = 900f,
            contentHeightPx = 1800f,
            density = 3f,
            scaledDensity = 3f,
            config = ReaderTypographyConfig(),
            context = app,
            horizontalPaddingPx = 60f
        )
        assertTrue(pages.isNotEmpty())
        val firstPage = pages.first()
        assertTrue(firstPage.lines.any { it.kind == LineKind.SUB_HEADING })
        assertTrue(firstPage.lines.any { it.kind == LineKind.LIST_ITEM })
        assertTrue(firstPage.lines.any { it.kind == LineKind.CODE })
        assertTrue(firstPage.codeBoxes.isNotEmpty())
        PageLayoutEngine.clearCache()

        // 2. CBZ 漫画导入与按需图片加载验证
        val cbzFile = File(app.cacheDir, "vol1.cbz")
        ZipOutputStream(cbzFile.outputStream()).use { z ->
            z.putNextEntry(ZipEntry("001.png"))
            z.write(tinyPng)
            z.closeEntry()
            z.putNextEntry(ZipEntry("002.png"))
            z.write(tinyPng)
            z.closeEntry()
        }
        val comicBook = repo.importPrivateFromUri(Uri.fromFile(cbzFile), listOf(mdBook)).getOrThrow()
        assertEquals("CBZ", comicBook.format)
        assertNotNull(comicBook.coverImagePath)
        val comicDoc = repo.loadDocument(comicBook)
        assertEquals(DocumentRenderMode.COMIC, comicDoc.renderMode)
        assertEquals(2, comicDoc.comicPages.size)
        val loadedBmp = repo.loadBookImage(comicDoc.effectiveSourcePath, comicDoc.comicPages.first().zipEntryPath, null, 480)
        assertNotNull(loadedBmp)
        loadedBmp?.recycle()

        // 3. 持久化重启后保留多种格式
        repo.saveState(listOf(mdBook, comicBook), emptyMap())
        val reloaded = LocalBookRepository(app).loadState().localBooks
        assertEquals(setOf("MD", "CBZ"), reloaded.map { it.format }.toSet())
    }
}
