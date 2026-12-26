package com.readingtogether.reader.ui.screens

import android.graphics.Bitmap
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.readingtogether.reader.data.AppTab
import com.readingtogether.reader.data.ReaderUiState
import com.readingtogether.reader.data.AppThemeMode
import com.readingtogether.reader.data.BookReadingTime
import com.readingtogether.reader.data.ProfileReadingStats
import com.readingtogether.reader.data.ReadingHistory
import com.readingtogether.reader.data.ReadingHistoryDay
import com.readingtogether.reader.data.ReadingHistoryBook
import com.readingtogether.reader.data.ChapterPreview
import com.readingtogether.reader.ui.theme.AccentLamp
import com.readingtogether.reader.ui.theme.DengyeTheme
import ui.feice.mochi.theme.MochiGraphics
import ui.feice.mochi.theme.MochiGraphicsLevel
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.Assert.*
import org.junit.runner.RunWith
import java.io.File
import java.time.LocalDate

/** Real rendered screen and platform graphics capability, same production fixtures
 * as software review. Run deliberately on an Android phone/emulator, not JVM.
 * PNGs contain only synthetic data, are saved to the app-private files directory,
 * and optionally exported to the AGP test-artifact directory in CI. */
@RunWith(AndroidJUnit4::class)
class EditorialRenderDeviceTest {
    @get:Rule val ui = createAndroidComposeRule<ComponentActivity>()
    private lateinit var previous: MochiGraphicsLevel
    @Before fun useHighMaterial() {
        previous = MochiGraphics.level
        MochiGraphics.level = MochiGraphicsLevel.High
        InstrumentationRegistry.getInstrumentation().sendStatus(0, Bundle().apply {
            putString("mochi", "High; shaders supported=${MochiGraphics.shaders}")
        })
    }
    @After fun restoreMaterial() { MochiGraphics.level = previous }

    private fun shot(name: String) {
        ui.waitForIdle()
        val bitmap = requireNotNull(InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot())
        assertTrue(bitmap.width >= 360 && bitmap.height >= 760)
        val samples = HashSet<Int>()
        for (y in 0 until bitmap.height step 8) for (x in 0 until bitmap.width step 8) samples += bitmap.getPixel(x, y)
        assertTrue("Actual screen color samples ${samples.size}", samples.size > 12)
        val dir = File(ui.activity.filesDir, "review-renders").apply { mkdirs() }
        val png = File(dir, "$name.png")
        png.outputStream().use {
            assertTrue("Encode actual native capture", bitmap.compress(Bitmap.CompressFormat.PNG, 100, it))
        }
        assertTrue("Native capture contains PNG data", png.length() > 1000)
        // UTP copies the additionalTestOutputDir before uninstalling the
        // application. Write the already encoded PNG through normal file I/O,
        // not a shell pipe (UiAutomation executes argv, not shell redirections).
        val args = InstrumentationRegistry.getArguments()
        if (args.getString("collectVresoReviewRenders") == "true") {
            require(Regex("[a-z0-9-]+").matches(name))
            val output = requireNotNull(args.getString("additionalTestOutputDir")?.takeIf { it.isNotBlank() }) {
                "AGP did not supply its additional test output directory"
            }
            val outputDir = File(output)
            assertTrue("AGP output directory exists", outputDir.isDirectory || outputDir.mkdirs())
            val exported = png.copyTo(File(outputDir, "$name.png"), overwrite = true)
            val encoded = png.readBytes()
            assertTrue("Native capture has PNG signature",
                encoded.copyOfRange(0, 8).contentEquals(byteArrayOf(
                    0x89.toByte(), 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a)))
            assertArrayEquals("Export the exact native capture bytes", encoded, exported.readBytes())
        }
        bitmap.recycle()
    }
    /** Mochi exposes the actual popup panel as an accessibility pane. Measure
     * this, not the icon anchor or a guessed modifier width. */
    private fun compactMenu(item: String, maxHeightDp: Float = 330f) {
        ui.onNodeWithText(item).assertIsDisplayed()
        val pane = ui.onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.PaneTitle) and
            hasAnyDescendant(hasText(item)), useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        val density = ui.activity.resources.displayMetrics.density
        val width = pane.width / density
        val height = pane.height / density
        assertTrue("Actual menu width $width dp", width in 158f..209f)
        assertTrue("Actual menu height $height dp", height > 40f && height <= maxHeightDp)
    }

    private fun dismissOutside(item: String) {
        // The native popup has its own full-window Compose root. Inject the outside tap there.
        ui.onNode(isRoot() and hasAnyDescendant(hasText(item))).performTouchInput {
            click(Offset(width * .05f, height * .92f))
        }
        ui.waitForIdle()
        ui.onNodeWithText(item).assertDoesNotExist()
    }

    private fun awaitCover(title: String) {
        ui.waitUntil(20_000) {
            ui.onAllNodes(hasContentDescription(title) and !hasClickAction(), useUnmergedTree = true)
                .fetchSemanticsNodes().isNotEmpty()
        }
    }
    @Test fun shelf() {
        val books = editorialBooks(ui.activity)
        var sort: String? = null
        ui.setContent { DengyeTheme(false, AccentLamp.MAPLE) {
            EditorialBrowsePreview(AppTab.SHELF) {
                ShelfScreen(ReaderUiState(books = books), {}, {}, {}, {}, {}, {}, {}, {}, {},
                    onShelfSort = { sort = it })
            }
        } }
        awaitCover(books.first().title)
        ui.onAllNodesWithText(books.first().title).onFirst().assertIsDisplayed()
        shot("01-shelf")
        val trigger = ui.onNodeWithContentDescription("排序与书架显示")
        trigger.performClick()
        compactMenu("按书名排序")
        shot("32-shelf-liquid-menu")
        dismissOutside("按书名排序")
        ui.runOnIdle { assertNull(sort) }
        trigger.performClick()
        ui.onNodeWithText("按书名排序").performClick()
        ui.waitForIdle()
        ui.onNodeWithText("按书名排序").assertDoesNotExist()
        ui.runOnIdle { assertEquals("title", sort) }
    }
    @Test fun libraryMenu() {
        val books = editorialBooks(ui.activity).map { it.copy(uploadedBy = "fixture-admin") }
        var selected: String? = null
        ui.setContent { DengyeTheme(false, AccentLamp.MAPLE) {
            EditorialBrowsePreview(AppTab.LIBRARY) {
                LibraryScreen(ReaderUiState(books = books, authToken = "review-no-network", isAdmin = true,
                    currentUserId = "fixture-admin",
                    serverBaseUrl = "https://example.invalid", activeTab = AppTab.LIBRARY), onQueryChange = {},
                    onSelectCategory = {}, onOpenDetail = {}, onToggleShelf = {}, onManageBook = { selected = it })
            }
        } }
        awaitCover(books.first().title)
        shot("02-library")
        ui.onAllNodesWithContentDescription("更多书目操作").onFirst().performClick()
        compactMenu("管理书目", maxHeightDp = 160f)
        shot("03-library-menu")
        dismissOutside("管理书目")
        ui.runOnIdle { assertNull(selected) }
        ui.onAllNodesWithContentDescription("更多书目操作").onFirst().performClick()
        ui.onNodeWithText("管理书目").performClick()
        ui.waitForIdle()
        ui.onNodeWithText("管理书目").assertDoesNotExist()
        ui.runOnIdle { assertEquals(books.first().id, selected) }
    }
    @Test fun detail() {
        val book = editorialBooks(ui.activity).first()
        var scrape = 0
        val chapters = listOf(ChapterPreview("第一卷 · 春日", 0, 0, 0, true),
            ChapterPreview("第一章　纸上的风", 0, 1, 0), ChapterPreview("第二章　灯火之间", 0, 1, 1),
            ChapterPreview("第二卷 · 秋夜", 0, 0, 2, true), ChapterPreview("第三章　旧日信封", 0, 1, 2))
        ui.setContent { DengyeTheme(false, AccentLamp.MAPLE) {
            BookDetailScreen(book, false, false, chaptersPreview = chapters, onBack = {}, onToggleIntro = {},
                onToggleShelf = {}, onSyncWeRead = {}, onOpenScraper = { scrape++ }, onStartRead = {})
        } }
        awaitCover(book.title)
        shot("04-detail")
        val trigger = ui.onNodeWithContentDescription("更多书目操作")
        trigger.performClick()
        compactMenu("在线查找书目信息…", maxHeightDp = 220f)
        shot("33-detail-liquid-menu")
        dismissOutside("在线查找书目信息…")
        ui.runOnIdle { assertEquals(0, scrape) }
        trigger.performClick()
        ui.onNodeWithText("在线查找书目信息…").performClick()
        ui.waitForIdle()
        ui.onNodeWithText("在线查找书目信息…").assertDoesNotExist()
        ui.runOnIdle { assertEquals(1, scrape) }
    }

    @Test fun profileHistory() {
        val books = editorialBooks(ui.activity).take(3).map { it.copy(isPrivateImport = true, inShelf = true) }
        var dark by mutableStateOf(false)
        var showingHistory by mutableStateOf(false)
        val today = LocalDate.now()
        val history = ReadingHistory((6 downTo 0).map { ago ->
            val date = today.minusDays(ago.toLong())
            val row = ReadingHistoryDay(date.toString(), "${date.monthValue}.${date.dayOfMonth}")
            when (ago) {
                0 -> row.copy(readerSeconds = 1500, wereadSeconds = 720,
                    books = listOf(
                        ReadingHistoryBook(books[0].id, books[0].title, books[0].author, 900, 720),
                        ReadingHistoryBook(books[1].id, books[1].title, books[1].author, 600, 0)
                    ))
                1 -> row.copy(readerSeconds = 1200, unattributedReaderSeconds = 480,
                    books = listOf(ReadingHistoryBook(books[1].id, books[1].title, books[1].author, 720, 0)))
                3 -> row.copy(readerSeconds = 2400, books = listOf(
                    ReadingHistoryBook(books[2].id, books[2].title, books[2].author, 2400, 0)))
                else -> row
            }
        })
        ui.setContent {
            val state = ReaderUiState(themeMode = if (dark) AppThemeMode.DARK else AppThemeMode.LIGHT,
                currentUsername = "paper_lamp", currentDisplayName = "书房主人",
                currentMotto = "Stay in middle", currentUserId = "synthetic-account",
                authToken = "synthetic-only", serverBaseUrl = "https://fixture.invalid", isAdmin = true,
                books = books, profileDeviceHistory = ProfileReadingStats(
                    localSeconds = 12600, streakDays = 3, totalAnnotations = 7, totalNotes = 2,
                    heatmapLevels = List(84) { if (it % 5 == 0) 2 else 0 }),
                profileDeviceBookTimes = mapOf(books[0].id to BookReadingTime(6000, 1800)))
            DengyeTheme(dark, AccentLamp.MAPLE) {
                if (showingHistory) ReadingHistoryScreen(history, books, false, null,
                    onBack = { showingHistory = false }, onRetry = {})
                else EditorialBrowsePreview(AppTab.PROFILE) {
                    ProfileScreen(state, {}, {}, {}, {}, {}, {},
                        onOpenReadingHistory = { showingHistory = true })
                }
            }
        }
        ui.onNodeWithText("书房主人", useUnmergedTree = true).assertIsDisplayed()
        ui.onNodeWithText("管理员", useUnmergedTree = true).assertIsDisplayed()
        ui.onNodeWithTag("profile-reading-history").assertIsDisplayed()
        shot("31-profile-refined-light")
        ui.runOnIdle { dark = true }
        shot("32-profile-refined-dark")
        ui.runOnIdle { dark = false }
        ui.onNodeWithTag("profile-reading-history").performClick()
        ui.onNodeWithText("最近七日").assertIsDisplayed()
        ui.onNodeWithTag("history-day-total-$today").assertTextEquals("37 分钟")
        ui.onNodeWithTag("history-book-$today-${books[0].id}").assertIsDisplayed()
        shot("33-reading-history-light")
        ui.runOnIdle { dark = true }
        shot("34-reading-history-dark")
        val yesterday = today.minusDays(1)
        ui.onNodeWithTag("history-day-$yesterday").performClick()
        ui.onNodeWithTag("reading-history-scroll").performScrollToNode(hasTestTag("history-day-total-$yesterday"))
        ui.onNodeWithTag("history-day-total-$yesterday").assertTextEquals("20 分钟")
        ui.onNodeWithTag("reading-history-scroll").performScrollToNode(hasTestTag("history-book-$yesterday-${books[1].id}"))
        ui.onNodeWithTag("history-book-$yesterday-${books[1].id}").assertIsDisplayed()
        ui.onNodeWithTag("reading-history-scroll").performScrollToNode(hasText("未分书时长"))
        ui.onNodeWithText("未分书时长").assertIsDisplayed()
        for (ago in 0L..6L) {
            val date = today.minusDays(ago)
            ui.onNodeWithTag("reading-history-scroll").performScrollToNode(hasTestTag("history-section-$date"))
            ui.onNodeWithTag("history-day-total-$date").assertExists()
        }
        shot("35-reading-history-older-days")
        ui.onNodeWithContentDescription("返回").performClick()
        ui.onNodeWithTag("profile-reading-history").assertIsDisplayed()
    }

}
