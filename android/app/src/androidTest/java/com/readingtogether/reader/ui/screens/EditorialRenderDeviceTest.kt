package com.readingtogether.reader.ui.screens

import android.graphics.Bitmap
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.readingtogether.reader.data.AppTab
import com.readingtogether.reader.data.ReaderUiState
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

/** Real rendered screen and platform graphics capability, same production fixtures
 * as software review. Run deliberately on an Android phone/emulator, not JVM.
 * PNGs contain only synthetic data, are saved to the app-private files directory,
 * and never contact a cloud server or send any information off the device. */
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
        File(dir, "$name.png").outputStream().use { assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) }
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
        val books = editorialBooks(ui.activity)
        var selected: String? = null
        ui.setContent { DengyeTheme(false, AccentLamp.MAPLE) {
            EditorialBrowsePreview(AppTab.LIBRARY) {
                LibraryScreen(ReaderUiState(books = books, authToken = "review-no-network", isAdmin = true,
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
}
