package com.readingtogether.reader.ui.screens

import android.net.Uri
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import com.readingtogether.reader.reader.engine.PageTurnMode
import com.readingtogether.reader.reader.engine.ReaderTypographyConfig
import com.readingtogether.reader.reader.parser.LocalBookRepository
import com.readingtogether.reader.ui.theme.AccentLamp
import com.readingtogether.reader.ui.theme.DengyeTheme
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import java.io.File
import java.util.UUID
import java.util.concurrent.atomic.AtomicInteger
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** Exercise the actual detail-to-reader route, document parsing, layout engine and Canvas. */
abstract class ReaderOpenCases {
    @get:Rule val ui = createComposeRule()

    protected open val paragraphCount = 72
    protected open val renderDispatcher: CoroutineDispatcher = Dispatchers.Default
    protected open fun reviewFrame(name: String) = Unit // Opt-in native screenshot harness only.

    protected open fun assertReaderFrame() {
        ui.onNodeWithContentDescription("阅读正文").assertIsDisplayed()
        val frame = ui.onRoot().captureToImage()
        assertTrue(frame.width > 100 && frame.height > 100)
    }

    @Test fun clickReadOpensARealImportedEpubAndCanUseEveryPageTurnMode() = openRealBook(completedDownload = false)

    @Test fun completedPublicEpubWithStaleRemotePositionOpensWithoutCrash() = openRealBook(completedDownload = true)

    private fun workerStacks(): String = Thread.getAllStackTraces()
        .filter { (thread, _) -> thread.name.contains("DefaultDispatcher", ignoreCase = true) }
        .entries.joinToString(separator = "\n", prefix = "\nWorkers:\n") { (thread, stack) ->
            "${thread.name}: ${thread.state}\n${stack.take(14).joinToString("\n")}"
        }

    private fun openRealBook(completedDownload: Boolean) {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val repository = LocalBookRepository(context)
        val file = File(context.cacheDir, "reader-open-${UUID.randomUUID()}.epub")
        ZipOutputStream(file.outputStream()).use { z ->
            fun entry(name: String, data: String) {
                z.putNextEntry(ZipEntry(name)); z.write(data.toByteArray(Charsets.UTF_8)); z.closeEntry()
            }
            entry("mimetype", "application/epub+zip")
            entry("META-INF/container.xml", """<container xmlns="urn:oasis:names:tc:opendocument:xmlns:container"><rootfiles><rootfile full-path="book.opf" media-type="application/oebps-package+xml"/></rootfiles></container>""")
            entry("book.opf", """<package xmlns="http://www.idpf.org/2007/opf" version="3.0"><metadata xmlns:dc="http://purl.org/dc/elements/1.1/"><dc:title>灯页测试</dc:title><dc:creator>作者</dc:creator></metadata><manifest><item id="a" href="a.xhtml" media-type="application/xhtml+xml"/><item id="b" href="b.xhtml" media-type="application/xhtml+xml"/></manifest><spine><itemref idref="a"/><itemref idref="b"/></spine></package>""")
            for ((fileName, chapter) in listOf("a.xhtml" to "第一章", "b.xhtml" to "第二章")) {
                entry(fileName, """<html xmlns="http://www.w3.org/1999/xhtml"><body><h1>$chapter</h1>""" +
                    (1..paragraphCount).joinToString("") { "<p>纸页之间，有一盏灯。在这个夜晚，我们读书。第 ${it} 段。</p>" } + "</body></html>")
            }
        }
        val imported = runBlocking { repository.importPrivateFromUri(Uri.fromFile(file), emptyList()).getOrThrow() }
        assertTrue(imported.isPrivateImport)
        // Bookstore metadata can be ahead of the downloaded edition. Keep a deliberately
        // stale remote "finished" position to cover bounds handling during document opening.
        val book = if (completedDownload) imported.copy(
            isPrivateImport = false, isRemoteBook = true, progress = 100f,
            chapterCount = 70, currentChapter = 69, currentCharOffset = 250_000,
            remoteFileUrl = "/api/books/shared/file"
        ) else imported
        assertTrue(file.delete()) // The reader must use the persisted app-private copy.
        val prepared = runBlocking { repository.prepareReadableBook(book, download = null) }
        assertEquals(book.localFilePath, prepared.localFilePath)
        assertEquals(2, runBlocking { repository.loadDocument(prepared).chapters.size })
        val saves = AtomicInteger()
        val toasts = mutableListOf<String>()
        val config = mutableStateOf(ReaderTypographyConfig())
        var opening by mutableStateOf(false)
        var requestedChapter by mutableStateOf<Int?>(null)
        try {
            ui.setContent {
                DengyeTheme(false, AccentLamp.MAPLE) {
                    Box(Modifier.fillMaxSize()) {
                        if (!opening) {
                            BookDetailScreen(book, false, false, onBack = {}, onToggleIntro = {}, onToggleShelf = {},
                                onSyncWeRead = {}, onOpenScraper = {}, onStartRead = { requestedChapter = it; opening = true })
                        } else {
                            ReaderScreen(book = book, initialChapterIndex = requestedChapter, typography = config.value,
                                repository = repository, bookAnnotations = emptyList(), bookBookmarks = emptyList(),
                                onTypographyChange = { config.value = it }, onProgressSave = { _, _, percent ->
                                    assertTrue(percent > 0f && percent <= 100f)
                                    saves.incrementAndGet()
                                }, onUpsertAnnotation = {}, onDeleteAnnotation = {}, onToggleBookmark = { _, _, _, _ -> },
                                onDeleteBookmark = {}, onRecordReadingSeconds = {}, onBack = { opening = false },
                                onShowToast = { toasts.add(it) }, renderDispatcher = renderDispatcher)
                        }
                    }
                }
            }
            fun waitActualReader(label: String) {
                try {
                    ui.waitUntil(30_000) {
                        ui.onAllNodesWithContentDescription("阅读正文").fetchSemanticsNodes().isNotEmpty()
                    }
                    assertReaderFrame()
                    ui.mainClock.advanceTimeByFrame()
                    ui.waitForIdle()
                } catch (failure: Throwable) {
                    throw AssertionError("$label: requested=$requestedChapter; opened=$opening; toasts=$toasts; " +
                        ui.onRoot(useUnmergedTree = true).printToString() + workerStacks(), failure)
                }
            }

            fun currentPageDescription(): String? = ui.onAllNodesWithContentDescription("阅读正文")
                .fetchSemanticsNodes().firstOrNull()?.config?.getOrNull(SemanticsProperties.StateDescription)

            fun turnRealPageAndVerifyProgress(label: String) {
                val startDescription = requireNotNull(currentPageDescription())
                val before = saves.get()
                ui.onNodeWithContentDescription("阅读正文").performTouchInput {
                    click(Offset(width * .85f, height * .5f))
                }
                try {
                    ui.waitUntil(15_000) {
                        currentPageDescription()?.let { it != startDescription } == true
                    }
                    ui.mainClock.advanceTimeBy(500)
                    ui.waitForIdle()
                    ui.waitUntil(10_000) { saves.get() > before }
                    assertReaderFrame()
                } catch (failure: Throwable) {
                    throw AssertionError("$label: from=$startDescription; to=${currentPageDescription()}; saves=$before→${saves.get()}; toasts=$toasts; " +
                        ui.onRoot(useUnmergedTree = true).printToString() + workerStacks(), failure)
                }
            }

            ui.onNodeWithText(if (completedDownload) "重读此书" else "开始阅读").assertIsDisplayed().performClick()
            waitActualReader("First open")
            if (!completedDownload) reviewFrame("15-reader-page")
            if (completedDownload) assertEquals(0, requestedChapter)
            turnRealPageAndVerifyProgress("Actual forward page")
            fun revealChrome() {
                ui.onRoot().performTouchInput { click(Offset(width * .5f, height * .5f)) }
                ui.onNodeWithContentDescription("搜索全书").assertIsDisplayed()
            }
            revealChrome()
            if (!completedDownload) reviewFrame("16-reader-chrome")
            ui.onNodeWithText("排版").assertIsDisplayed().performClick()
            ui.onNodeWithText("翻页动画").performScrollTo().assertIsDisplayed()
            if (!completedDownload) reviewFrame("17-reader-layout")
            ui.onNodeWithText("完成").performClick()
            for (mode in PageTurnMode.entries) {
                ui.runOnIdle { config.value = config.value.copy(turnMode = mode) }
                ui.waitForIdle()
                assertReaderFrame()
            }
            if (completedDownload) {
                // A shelf quick-open can resume the same cached file without choosing a chapter.
                // Recreate the reader at deliberately stale 70-chapter remote metadata.
                ui.runOnIdle { opening = false }
                ui.waitForIdle()
                ui.runOnIdle {
                    requestedChapter = null
                    config.value = ReaderTypographyConfig()
                    opening = true
                }
                waitActualReader("Resume stale position")
                assertTrue(requireNotNull(currentPageDescription()).startsWith("第二章"))
                turnRealPageAndVerifyProgress("Actual turn after stale resume")
            }
        } finally {
            ui.runOnIdle { opening = false }
            // Delete only our synthetic imported copy.
            book.localFilePath?.let { File(it).parentFile?.deleteRecursively() }
        }
    }
}
