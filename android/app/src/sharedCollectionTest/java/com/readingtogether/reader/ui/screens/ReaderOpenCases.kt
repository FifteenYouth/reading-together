package com.readingtogether.reader.ui.screens

import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.lifecycle.Lifecycle
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import com.readingtogether.reader.reader.engine.PageTurnMode
import com.readingtogether.reader.reader.engine.HeaderSlot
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
import java.util.concurrent.atomic.AtomicReference
import kotlin.coroutines.CoroutineContext
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** Deterministically pause actual native worker dispatch, not substitute a page
 * renderer. Releasing dispatch runs the unmodified production layout/render path. */
private class ReaderTestDispatchGate(private val delegate: CoroutineDispatcher) : CoroutineDispatcher() {
    private val lock = Any()
    @Volatile private var paused = false
    private val pending = mutableListOf<Pair<CoroutineContext, Runnable>>()
    fun pause() { synchronized(lock) { paused = true } }
    fun resume() {
        val queued = synchronized(lock) { paused = false; pending.toList().also { pending.clear() } }
        queued.forEach { (context, task) -> delegate.dispatch(context, task) }
    }
    override fun isDispatchNeeded(context: CoroutineContext): Boolean = paused || delegate.isDispatchNeeded(context)
    override fun dispatch(context: CoroutineContext, block: Runnable) {
        synchronized(lock) {
            if (paused) { pending += context to block; return }
        }
        delegate.dispatch(context, block)
    }
}

/** Exercise the actual detail-to-reader route, document parsing, layout engine and Canvas. */
abstract class ReaderOpenCases {
    @get:Rule val ui = createAndroidComposeRule<ComponentActivity>()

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
        var phase = "prepare EPUB fixture"
        fun mark(label: String) {
            phase = label
            android.util.Log.i("DengyeReaderSmoke", "completedDownload=$completedDownload: $label")
        }
        fun hierarchySummary(): String = runCatching {
            ui.onRoot(useUnmergedTree = true).printToString()
        }.getOrElse { "Hierarchy unavailable: ${it.javaClass.simpleName}: ${it.message}" }
        // A single transition frame may have no registered Compose root. Wait for it
        // boundedly; never swallow another error or skip body/native pixel assertions.
        fun <T> whenHierarchyExists(read: () -> T): T? = try { read() }
        catch (failure: IllegalStateException) {
            if (failure.message?.contains("No compose hierarchies found", ignoreCase = true) == true) null
            else throw failure
        }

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
        val actualDocument = runBlocking { repository.loadDocument(prepared) }
        assertEquals(2, actualDocument.chapters.size)
        val saves = AtomicInteger()
        val typographyWrites = AtomicInteger()
        val lastProgress = AtomicReference<Triple<Int, Int, Float>?>(null)
        val dispatchGate = ReaderTestDispatchGate(renderDispatcher)
        val toasts = mutableListOf<String>()
        val config = mutableStateOf(if (completedDownload) ReaderTypographyConfig()
            else ReaderTypographyConfig(headerRight = HeaderSlot.BATTERY))
        var opening by mutableStateOf(false)
        var requestedChapter by mutableStateOf<Int?>(null)
        try {
            // Explicit activity scenario prevents a previous instrumentation Activity
            // from leaving this fixture's host stopped during the long native file setup.
            ui.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
            mark("mount detail")
            ui.setContent {
                DengyeTheme(false, AccentLamp.MAPLE) {
                    Box(Modifier.fillMaxSize()) {
                        if (!opening) {
                            BookDetailScreen(book, false, false, onBack = {}, onToggleIntro = {}, onToggleShelf = {},
                                onSyncWeRead = {}, onOpenScraper = {}, onStartRead = { requestedChapter = it; opening = true })
                        } else {
                            ReaderScreen(book = book, initialChapterIndex = requestedChapter, typography = config.value,
                                repository = repository, bookAnnotations = emptyList(), bookBookmarks = emptyList(),
                                onTypographyChange = { config.value = it; typographyWrites.incrementAndGet() },
                                onProgressSave = { chapter, offset, percent ->
                                    assertTrue(percent > 0f && percent <= 100f)
                                    lastProgress.set(Triple(chapter, offset, percent))
                                    saves.incrementAndGet()
                                }, onUpsertAnnotation = {}, onDeleteAnnotation = {}, onToggleBookmark = { _, _, _, _ -> },
                                onDeleteBookmark = {}, onRecordReadingSeconds = {}, onBack = { opening = false },
                                onShowToast = { toasts.add(it) }, renderDispatcher = dispatchGate)
                        }
                    }
                }
            }
            fun waitActualReader(label: String) {
                mark(label)
                try {
                    ui.waitUntil(30_000) {
                        whenHierarchyExists {
                            ui.onAllNodesWithContentDescription("阅读正文").fetchSemanticsNodes().isNotEmpty()
                        } == true
                    }
                    assertReaderFrame()
                    ui.mainClock.advanceTimeByFrame()
                    ui.waitForIdle()
                } catch (failure: Throwable) {
                    throw AssertionError("$label: requested=$requestedChapter; opened=$opening; toasts=$toasts; " +
                        hierarchySummary() + workerStacks(), failure)
                }
            }

            fun currentPageDescription(): String? = whenHierarchyExists {
                ui.onAllNodesWithContentDescription("阅读正文")
                    .fetchSemanticsNodes().firstOrNull()?.config?.getOrNull(SemanticsProperties.StateDescription)
            }

            fun turnRealPageAndVerifyProgress(label: String, backwards: Boolean = false, useSwipe: Boolean = false) {
                mark(label)
                val startDescription = requireNotNull(currentPageDescription())
                val before = saves.get()
                ui.onNodeWithContentDescription("阅读正文").performTouchInput {
                    if (useSwipe) {
                        val startX = width * if (backwards) .22f else .78f
                        val endX = width * if (backwards) .78f else .22f
                        swipe(Offset(startX, height * .52f), Offset(endX, height * .52f), durationMillis = 350)
                    } else click(Offset(width * if (backwards) .15f else .85f, height * .5f))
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
                        hierarchySummary() + workerStacks(), failure)
                }
            }

            val readLabel = if (completedDownload) "重读此书" else "开始阅读"
            ui.waitUntil(15_000) {
                whenHierarchyExists { ui.onAllNodesWithText(readLabel).fetchSemanticsNodes().isNotEmpty() } == true
            }
            mark("click detail reading action")
            ui.onNodeWithText(readLabel).assertIsDisplayed().performClick()
            waitActualReader("First open")
            if (!completedDownload) reviewFrame("15-reader-page")
            if (completedDownload) assertEquals(0, requestedChapter)
            turnRealPageAndVerifyProgress("Actual forward page")
            fun revealChrome() {
                mark("reveal reader controls")
                ui.onRoot().performTouchInput { click(Offset(width * .5f, height * .5f)) }
                ui.onNodeWithContentDescription("搜索全书").assertIsDisplayed()
            }
            revealChrome()
            if (!completedDownload) reviewFrame("16-reader-chrome")
            if (!completedDownload) {
                ui.onNodeWithText("外观").assertIsDisplayed().performClick()
                reviewFrame("32-reader-compact-appearance")
                ui.onNodeWithText("排版").assertIsDisplayed().performClick()
            } else {
                ui.onNodeWithText("排版").assertIsDisplayed().performClick()
            }
            if (!completedDownload) {
                ui.onNodeWithContentDescription("字距").performScrollTo().assertIsDisplayed()
                reviewFrame("23-reader-typography-spacing")
                mark("hold native reflow and drag real character-spacing slider")
                fun bodyNode() = ui.onNodeWithContentDescription("阅读正文").fetchSemanticsNode().config
                val before = bodyNode()
                val beforeAnchor = before[ReaderLogicalAnchorKey]
                val beforeStart = before[ReaderPageStartKey]
                val beforeEnd = before[ReaderPageEndKey]
                val beforeProgress = lastProgress.get()
                val beforeWrites = typographyWrites.get()
                assertTrue("Forward page must use a real nonzero canonical offset", beforeAnchor > 0)
                assertTrue(before[ReaderBatteryLabelKey].startsWith("电量 "))
                val letterSlider = ui.onNodeWithContentDescription("字距")
                letterSlider.performScrollTo().assertIsDisplayed()
                dispatchGate.pause()
                try {
                    letterSlider.performTouchInput {
                        down(center)
                        moveTo(center + Offset(width * .14f, 0f))
                        moveTo(center + Offset(width * .34f, 0f))
                    }
                    assertEquals("Draft drag must not repaginate", beforeWrites, typographyWrites.get())
                    assertEquals(0f, config.value.letterSpacingEm, .0001f)
                    letterSlider.performTouchInput { up() }
                    ui.waitForIdle()
                    assertEquals(beforeWrites + 1, typographyWrites.get())
                    assertTrue(config.value.letterSpacingEm > 0f)
                    // The actual target has changed, but native layout is paused.
                    // The old real body and exact old geometry must still exist.
                    ui.onNodeWithContentDescription("阅读正文").assertIsDisplayed()
                    assertEquals(0f, bodyNode()[ReaderAppliedTrackingKey], .0001f)
                    assertEquals(beforeStart, bodyNode()[ReaderPageStartKey])
                    assertEquals(beforeEnd, bodyNode()[ReaderPageEndKey])
                    assertEquals(beforeAnchor, bodyNode()[ReaderLogicalAnchorKey])

                    // Supersede the outstanding typography request with an actual
                    // accessible line-spacing commit. Still no fake/blank preview.
                    ui.onNodeWithContentDescription("行距").performScrollTo()
                        .performSemanticsAction(SemanticsActions.SetProgress) { it(2.45f) }
                    ui.waitForIdle()
                    assertEquals(beforeWrites + 2, typographyWrites.get())
                    assertEquals(2.45f, config.value.lineHeightMultiplier, .0001f)
                    assertEquals(before[ReaderAppliedLineHeightKey], bodyNode()[ReaderAppliedLineHeightKey], .0001f)
                    assertEquals(beforeProgress, lastProgress.get())
                    reviewFrame("24-reader-old-page-during-reflow")
                } finally { dispatchGate.resume() }
                mark("publish latest native spacing at original logical anchor")
                ui.waitUntil(30_000) {
                    whenHierarchyExists {
                        val node = bodyNode()
                        kotlin.math.abs(node[ReaderAppliedTrackingKey] - config.value.letterSpacingEm) < .0001f &&
                            kotlin.math.abs(node[ReaderAppliedLineHeightKey] - 2.45f) < .0001f
                    } == true
                }
                val after = bodyNode()
                assertEquals(beforeAnchor, after[ReaderLogicalAnchorKey])
                assertTrue("New actual glyph page must contain the old canonical anchor",
                    beforeAnchor in after[ReaderPageStartKey] until after[ReaderPageEndKey])
                assertEquals("Layout changes must not rewrite logical reading progress", beforeProgress, lastProgress.get())
                assertReaderFrame()
                reviewFrame("25-reader-applied-reflow")
                mark("change actual reader header through compact inline options")
                ui.onNodeWithContentDescription("页眉左").performScrollTo().performClick()
                ui.onNodeWithContentDescription("页眉左：书名").performScrollTo().assertIsDisplayed()
                reviewFrame("31-reader-metadata-inline-in-context")
                ui.onNodeWithContentDescription("页眉左：书名").performClick()
                assertEquals(HeaderSlot.BOOK, config.value.headerLeft)
                ui.onNodeWithContentDescription("页眉左").performScrollTo().performClick()
                ui.onNodeWithContentDescription("页眉左：章名").performScrollTo().assertIsDisplayed().performClick()
                assertEquals(HeaderSlot.CHAPTER, config.value.headerLeft)
                assertEquals(beforeAnchor, bodyNode()[ReaderLogicalAnchorKey])
            }
            ui.onNodeWithText("翻页动画").performScrollTo().assertIsDisplayed()
            if (!completedDownload) reviewFrame("17-reader-layout")
            ui.onNodeWithText("完成").performClick()
            if (ui.onAllNodesWithContentDescription("搜索全书").fetchSemanticsNodes().isNotEmpty()) {
                ui.onNodeWithContentDescription("阅读正文").performTouchInput { click(center) }
            }
            if (!completedDownload) {
                reviewFrame("30-reader-page-after-spacing")
                // Actual whole-book progress and seek use the same canonical
                // character coordinate, not a separate chapter index.
                mark("seek real EPUB by whole-book percentage")
                revealChrome()
                val slider = ui.onNode(hasContentDescription("阅读进度") and
                    SemanticsMatcher.keyIsDefined(SemanticsActions.SetProgress))
                fun assertActualThumb() {
                    val saved = requireNotNull(lastProgress.get())
                    val thumb = slider.fetchSemanticsNode().config[SemanticsProperties.ProgressBarRangeInfo].current
                    assertEquals("Actual persisted reading progress is the slider position", saved.third, thumb, .05f)
                    ui.onNodeWithText(String.format(java.util.Locale.US, "%.1f%%", thumb)).assertIsDisplayed()
                }
                assertActualThumb()
                reviewFrame("34-reader-progress-synced")
                slider.performSemanticsAction(SemanticsActions.SetProgress) { it(100f) }
                ui.waitUntil(30_000) { lastProgress.get()?.let { it.first == actualDocument.chapters.lastIndex && it.third >= 99.99f } == true }
                waitActualReader("Seek to actual final page")
                if (ui.onAllNodesWithContentDescription("阅读进度").fetchSemanticsNodes().isEmpty()) revealChrome()
                assertActualThumb()
                slider.performSemanticsAction(SemanticsActions.SetProgress) { it(40f) }
                val target = (actualDocument.chapters.sumOf { it.totalChars.toLong() } * .4).toInt()
                ui.waitUntil(30_000) {
                    lastProgress.get()?.let { it.first == 0 && kotlin.math.abs(it.second - target) <= 1 } == true
                }
                waitActualReader("Seek to actual logical offset inside first chapter")
                if (ui.onAllNodesWithContentDescription("阅读进度").fetchSemanticsNodes().isEmpty()) revealChrome()
                assertActualThumb()
                reviewFrame("35-reader-after-percent-seek")
                // Subsequent reading gestures must target the page, not the HUD.
                ui.onNodeWithContentDescription("阅读正文").performTouchInput { click(center) }
            }
            for (mode in PageTurnMode.entries) {
                mark("change page turn mode to ${mode.name}")
                ui.runOnIdle { config.value = config.value.copy(turnMode = mode) }
                waitActualReader("Verify ${mode.name} mode")
                // The two lightweight modes must perform actual finger-driven
                // transitions, not merely mount a static canvas.
                if (!completedDownload && mode in listOf(PageTurnMode.COVER, PageTurnMode.SLIDE)) {
                    turnRealPageAndVerifyProgress("${mode.name} forward drag", useSwipe = true)
                    turnRealPageAndVerifyProgress("${mode.name} reverse drag", backwards = true, useSwipe = true)
                }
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
            mark("complete")
        } catch (failure: Throwable) {
            throw AssertionError("Reader smoke failed during $phase; activity=" +
                runCatching { ui.activityRule.scenario.state }.getOrNull() + "; opened=$opening; toasts=$toasts; " +
                hierarchySummary() + workerStacks(), failure)
        } finally {
            dispatchGate.resume()
            // Cleanup must not replace the original failure if the host has already closed.
            runCatching { ui.runOnUiThread { opening = false } }
            runCatching { ui.waitForIdle() }
            // Delete only our synthetic imported copy.
            book.localFilePath?.let { File(it).parentFile?.deleteRecursively() }
        }
    }
}
