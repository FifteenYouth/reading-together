package com.readingtogether.reader.ui.screens

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import ui.feice.mochi.theme.MochiGraphics
import ui.feice.mochi.theme.MochiGraphicsLevel
import org.junit.Before
import org.junit.After
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.readingtogether.reader.data.AppTab
import com.readingtogether.reader.data.BookReadingStatSummary
import com.readingtogether.reader.reader.engine.ReaderTypographyConfig
import com.readingtogether.reader.reader.engine.PageTurnMode
import com.readingtogether.reader.reader.parser.ComicArchiveParser
import com.readingtogether.reader.reader.parser.LocalBookRepository
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import com.readingtogether.reader.data.ChapterPreview
import com.readingtogether.reader.data.ReaderUiState
import com.readingtogether.reader.data.ProfileReadingStats
import com.readingtogether.reader.reader.engine.PaperTheme
import com.readingtogether.reader.reader.parser.ParsedChapter
import com.readingtogether.reader.reader.parser.ReaderBlock
import com.readingtogether.reader.reader.parser.ReaderDocument
import com.readingtogether.reader.reader.parser.TocNode
import com.readingtogether.reader.ui.components.DengyeSplashOverlay
import com.readingtogether.reader.ui.components.LiteraryBookCover
import com.readingtogether.reader.ui.components.VersoBrandFrame
import com.readingtogether.reader.ui.theme.AccentLamp
import com.readingtogether.reader.ui.theme.DengyeTheme
import dev.chrisbanes.haze.HazeState
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.annotation.LooperMode
import java.io.File

/**
 * Render the production composables, using synthetic book metadata and real local
 * cover image files. These are not design mockups. Screenshot writing is opt-in
 * for review; the layout and actual menu/navigation assertions run on CI too.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w360dp-h792dp-port-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
class EditorialRenderTest {
    @get:Rule val ui = createAndroidComposeRule<ComponentActivity>()
    private lateinit var originalGraphics: MochiGraphicsLevel
    private var originalCaptureMode: String? = null

    @Before fun prepareSoftwareReviewCapture() {
        originalGraphics = MochiGraphics.level
        originalCaptureMode = System.getProperty("robolectric.pixelCopyRenderMode")
        if (!System.getenv("VRESO_RENDER_DIR").isNullOrBlank()) {
            // Robolectric's native software screenshot supports actual window layers,
            // not the hardware refraction framebuffer. Use the library's supported
            // solid material fallback for this visual audit only; shipping stays High.
            MochiGraphics.level = MochiGraphicsLevel.Mid
            System.setProperty("robolectric.pixelCopyRenderMode", "software")
        }
    }

    @After fun restoreGraphics() {
        MochiGraphics.level = originalGraphics
        originalCaptureMode?.let { System.setProperty("robolectric.pixelCopyRenderMode", it) }
            ?: System.clearProperty("robolectric.pixelCopyRenderMode")
    }
    private fun shot(filename: String) {
        val output = System.getenv("VRESO_RENDER_DIR")?.takeIf { it.isNotBlank() } ?: return
        ui.waitForIdle()
        // Robolectric's UiAutomation screenshot composes the actual activity and
        // popup windows on native Canvas when pixelCopyRenderMode=software. It
        // avoids the unavailable hardware window PixelCopy surface, and captures
        // the real Mochi menu instead of only the activity underneath it.
        val bitmap = requireNotNull(InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot())
        assertTrue("Actual native Compose screenshot dimensions", bitmap.width >= 360 && bitmap.height >= 760)
        val samples = HashSet<Int>()
        for (y in 0 until bitmap.height step 8) for (x in 0 until bitmap.width step 8) samples += bitmap.getPixel(x, y)
        assertTrue("Rendered page must contain actual content; colors=${samples.size}", samples.size > 12)
        val dir = File(output).apply { mkdirs() }
        File(dir, "$filename.png").outputStream().use {
            assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it))
        }
        bitmap.recycle()
    }

    private fun awaitCover(title: String) {
        // The image is decoded on IO by the real cover component.
        ui.waitUntil(8_000) {
            ui.onAllNodes(hasContentDescription(title) and !hasClickAction(), useUnmergedTree = true)
                .fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun compactCollectionMenu(item: String, maxHeightDp: Float = 330f) {
        ui.onNodeWithText(item).assertIsDisplayed()
        val pane = ui.onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.PaneTitle) and
            hasAnyDescendant(hasText(item)), useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        val density = ui.activity.resources.displayMetrics.density
        val width = pane.width / density
        val height = pane.height / density
        assertTrue("Actual collection menu width $width dp", width in 158f..209f)
        assertTrue("Actual collection menu height $height dp", height > 40f && height <= maxHeightDp)
    }

    private fun dismissCollectionMenu(item: String) {
        // The native popup has its own full-window Compose root. Inject the outside tap there.
        ui.onNode(isRoot() and hasAnyDescendant(hasText(item))).performTouchInput {
            click(Offset(width * .05f, height * .92f))
        }
        ui.waitForIdle()
        ui.onNodeWithText(item).assertDoesNotExist()
    }

    @Test fun groupedBooksShareOneFolderAndOpenInBothShelfLayouts() {
        val books = editorialBooks(ui.activity)
        val membership = books.drop(2).mapIndexed { i, book ->
            book.id to if (i < 4) "现代小说" else if (i < 6) "随笔" else "1"
        }.toMap()
        var layout by mutableStateOf("grid")
        ui.setContent {
            DengyeTheme(false, AccentLamp.MAPLE) {
                EditorialBrowsePreview(AppTab.SHELF) {
                    ShelfScreen(ReaderUiState(books = books, shelfGroups = membership.values.distinct(),
                        bookShelfGroupMap = membership, shelfViewMode = layout), {}, {}, {}, {}, {}, {}, {}, {}, {})
                }
            }
        }
        awaitCover(books[5].title)
        ui.onAllNodesWithText("现代小说").assertCountEquals(1)
        ui.onAllNodesWithText("1").assertCountEquals(1)
        ui.onNodeWithTag("shelf-cover-editorial-2", useUnmergedTree = true).assertDoesNotExist()
        ui.onNodeWithTag("shelf-cover-editorial-1", useUnmergedTree = true).assertIsDisplayed()
        shot("shelf-grouped")
        ui.onNodeWithTag("shelf-folder-现代小说").performClick()
        ui.onNodeWithTag("shelf-cover-editorial-2", useUnmergedTree = true).assertIsDisplayed()
        ui.onNodeWithTag("shelf-cover-editorial-0", useUnmergedTree = true).assertDoesNotExist()
        awaitCover(books[2].title)
        shot("shelf-open-folder")
        ui.onNodeWithContentDescription("返回书架").performClick()
        ui.runOnIdle { layout = "spine" }
        ui.onNodeWithTag("shelf-folder-现代小说").performClick()
        ui.onNodeWithTag("shelf-list-editorial-2").assertIsDisplayed()
        ui.onNodeWithTag("shelf-list-editorial-0").assertDoesNotExist()
    }

    @Test fun missingCoversRenderBookDesigns() {
        val books = editorialBooks(ui.activity).map { it.copy(coverImagePath = null) }
        ui.setContent {
            DengyeTheme(false, AccentLamp.MAPLE) {
                EditorialBrowsePreview(AppTab.SHELF) {
                    ShelfScreen(ReaderUiState(books = books, shelfHideHero = true), {}, {}, {}, {}, {}, {}, {}, {}, {})
                }
            }
        }
        ui.onNodeWithText("无封面").assertDoesNotExist()
        ui.onAllNodesWithContentDescription(books.first().title, useUnmergedTree = true).onFirst().assertExists()
        shot("39-fallback-covers")
    }

    @Test fun actualPopulatedShelfAndRectangularCovers() {
        val fixture = editorialBooks(ui.activity)
        var sort: String? = null
        ui.setContent {
            DengyeTheme(false, AccentLamp.MAPLE) {
                EditorialBrowsePreview(AppTab.SHELF) {
                    ShelfScreen(ReaderUiState(books = fixture), {}, {}, {}, {}, {}, {}, {}, {}, {},
                        onShelfSort = { sort = it })
                }
            }
        }
        awaitCover(fixture.first().title)
        ui.onAllNodesWithText("纸灯小径").onFirst().assertIsDisplayed()
        val row = ui.onNodeWithTag("shelf-covers-editorial-0").fetchSemanticsNode().boundsInRoot
        val root = ui.onRoot().fetchSemanticsNode().boundsInRoot
        assertTrue("Populated shelf first cover row: ${row.top / root.height}", row.top / root.height <= .35f)
        val cover = ui.onNodeWithTag("shelf-cover-editorial-0", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        assertTrue(kotlin.math.abs(cover.width / cover.height - 2f / 3f) < .025f)
        shot("01-shelf")
        val trigger = ui.onNodeWithContentDescription("排序与书架显示")
        trigger.performClick()
        compactCollectionMenu("按书名排序")
        shot("32-shelf-liquid-menu")
        dismissCollectionMenu("按书名排序")
        ui.runOnIdle { assertNull(sort) }
        trigger.performClick()
        ui.onNodeWithText("按书名排序").performClick()
        ui.waitForIdle()
        ui.onNodeWithText("按书名排序").assertDoesNotExist()
        ui.runOnIdle { assertEquals("title", sort) }
    }

    @Test fun actualCoversKeepNaturalProportionsWithinUniformSlots() {
        val books = editorialBooks(ui.activity)
        fun adjusted(index: Int, width: Int, height: Int): com.readingtogether.reader.data.BookItem {
            val image = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            image.eraseColor(android.graphics.Color.rgb(75 + index * 30, 88, 105))
            val file = File(ui.activity.cacheDir, "varied-aspect-$index.png")
            file.outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
            image.recycle()
            return books[index].copy(coverImagePath = file.absolutePath)
        }
        val wide = adjusted(0, 240, 180)
        val slim = adjusted(1, 120, 270)
        ui.setContent {
            DengyeTheme(false, AccentLamp.MAPLE) {
                Row {
                    LiteraryBookCover(wide, Modifier.size(100.dp, 150.dp).testTag("wide-slot"))
                    LiteraryBookCover(slim, Modifier.size(100.dp, 150.dp).testTag("slim-slot"))
                }
            }
        }
        awaitCover(wide.title); awaitCover(slim.title)
        fun ratio(title: String) = ui.onNodeWithContentDescription(title, useUnmergedTree = true)
            .fetchSemanticsNode().boundsInRoot.let { it.width / it.height }
        assertTrue(kotlin.math.abs(ratio(wide.title) - 240f / 180f) < .03f)
        assertTrue(kotlin.math.abs(ratio(slim.title) - 120f / 270f) < .03f)
        assertEquals(ui.onNodeWithTag("wide-slot").fetchSemanticsNode().boundsInRoot.width,
            ui.onNodeWithTag("slim-slot").fetchSemanticsNode().boundsInRoot.width)
    }

    @Test fun actualCatalogueAndGlassyAdminMenu() {
        val fixture = editorialBooks(ui.activity).map { it.copy(uploadedBy = "fixture-admin") }
        var selected: String? = null
        ui.setContent {
            DengyeTheme(false, AccentLamp.MAPLE) {
                EditorialBrowsePreview(AppTab.LIBRARY) {
                    LibraryScreen(ReaderUiState(books = fixture, authToken = "fixture-no-network",
                        serverBaseUrl = "https://example.invalid", isAdmin = true, currentUserId = "fixture-admin", activeTab = AppTab.LIBRARY),
                        onQueryChange = {}, onSelectCategory = {}, onOpenDetail = {}, onToggleShelf = {},
                        onManageBook = { selected = it })
                }
            }
        }
        awaitCover(fixture.first().title)
        ui.onAllNodesWithText("纸灯小径").onFirst().assertIsDisplayed()
        shot("02-library")
        ui.onAllNodesWithContentDescription("更多书目操作").onFirst().performClick()
        compactCollectionMenu("管理书目", maxHeightDp = 160f)
        shot("03-library-menu")
        dismissCollectionMenu("管理书目")
        ui.runOnIdle { assertNull(selected) }
        ui.onAllNodesWithContentDescription("更多书目操作").onFirst().performClick()
        ui.onNodeWithText("管理书目").performClick()
        ui.waitForIdle()
        ui.onNodeWithText("管理书目").assertDoesNotExist()
        ui.runOnIdle { assertEquals(fixture.first().id, selected) }
    }

    @Test fun actualEditorialDetailWithTocExpanded() {
        val book = editorialBooks(ui.activity).first()
        var scrape = 0
        val chapters = listOf(
            ChapterPreview("第一卷 · 春日", 0, 0, 0, true),
            ChapterPreview("第一部 · 渡口", 0, 1, 0, true),
            ChapterPreview("第一章　纸上的风", 0, 2, 0),
            ChapterPreview("第二章　灯火之间", 3, 2, 1),
            ChapterPreview("第三章　旧日信封", 0, 2, 2),
            ChapterPreview("第二部 · 旅途", 0, 1, 3, true),
            ChapterPreview("第四章　路边花园", 0, 2, 3),
            ChapterPreview("第二卷 · 秋夜", 0, 0, 4, true),
            ChapterPreview("第五章　静夜", 0, 1, 4)
        )
        ui.setContent {
            DengyeTheme(false, AccentLamp.MAPLE) {
                BookDetailScreen(book, false, false, chaptersPreview = chapters,
                    onBack = {}, onToggleIntro = {}, onToggleShelf = {},
                    onSyncWeRead = {}, onOpenScraper = { scrape++ }, onStartRead = {})
            }
        }
        awaitCover(book.title)
        shot("04-detail")
        val trigger = ui.onNodeWithContentDescription("更多书目操作")
        trigger.performClick()
        compactCollectionMenu("在线查找书目信息…", maxHeightDp = 220f)
        shot("33-detail-liquid-menu")
        dismissCollectionMenu("在线查找书目信息…")
        ui.runOnIdle { assertEquals(0, scrape) }
        trigger.performClick()
        ui.onNodeWithText("在线查找书目信息…").performClick()
        ui.waitForIdle()
        ui.onNodeWithText("在线查找书目信息…").assertDoesNotExist()
        ui.runOnIdle { assertEquals(1, scrape) }
        val list = ui.onNodeWithTag("book-detail-content")
        list.performScrollToNode(hasContentDescription("展开：第一卷 · 春日"))
        ui.onNodeWithContentDescription("展开：第一卷 · 春日").performClick()
        list.performScrollToNode(hasContentDescription("展开：第一部 · 渡口"))
        ui.onNodeWithContentDescription("展开：第一部 · 渡口").performClick()
        list.performScrollToNode(hasText("第三章　旧日信封"))
        ui.onNodeWithText("第三章　旧日信封").assertIsDisplayed()
        // Scroll the actual nested list above the floating read-action bar.
        list.performTouchInput { swipeUp(startY = height * .72f, endY = height * .33f, durationMillis = 350) }
        shot("05-detail-toc")
    }

    @Test fun comicOnlyRecordsDecodedPagesAndKeepsPositionOnModeChange() {
        val book = editorialBooks(ui.activity).first()
        val file = File(ui.activity.cacheDir, "sample.cbz")
        val repo = LocalBookRepository(ui.activity)
        ZipOutputStream(file.outputStream()).use { zip ->
            for (i in 1..3) {
                zip.putNextEntry(ZipEntry("第 $i 话/page.png"))
                if (i == 3) zip.write(byteArrayOf(1, 2, 3)) else {
                    val bitmap = Bitmap.createBitmap(360, 840, Bitmap.Config.ARGB_8888)
                    bitmap.eraseColor(0xfffaf5e8.toInt())
                    android.graphics.Canvas(bitmap).drawText("Page $i", 92f, 420f,
                        android.graphics.Paint().apply { textSize = 42f })
                    bitmap.compress(Bitmap.CompressFormat.PNG, 100, zip)
                    bitmap.recycle()
                }
                zip.closeEntry()
            }
        }
        val doc = ComicArchiveParser.parseDocument(book.id, book.title, file).getOrThrow()
        val saved = mutableListOf<Int>()
        var readable = false
        ui.setContent {
            DengyeTheme(false, AccentLamp.MAPLE) {
                ComicReaderView(book, doc, 1, ReaderTypographyConfig(), repo, emptyList(),
                    BookReadingStatSummary(), 0, {}, { readable = it },
                    { page, _, _ -> saved.add(page) }, { _, _, _, _ -> }, {}, {})
            }
        }
        ui.waitUntil(10000) { readable }
        ui.onNodeWithContentDescription("漫画第 2 页").performTouchInput { click() }
        ui.onNodeWithText("普通左翻").assertIsDisplayed()
        shot("36-comic-controls")
        ui.onNodeWithText("普通左翻").performTouchInput { click() }
        ui.waitForIdle()
        assertEquals(listOf(1), saved.distinct())
        ui.onNodeWithContentDescription("漫画第 2 页").performTouchInput { swipeLeft() }
        ui.waitUntil(10000) { !readable }
        ui.onNodeWithText("第 3 页图片无法显示").assertIsDisplayed()
        assertEquals(listOf(1), saved.distinct())
    }

    @Test fun internalEpubLinkAndReturnUseTheActualCanvas() = linkRoundTrip(PageTurnMode.SIMULATION)
    @Test fun coverEpubLinkAndReturn() = linkRoundTrip(PageTurnMode.COVER)
    @Test fun slideEpubLinkAndReturn() = linkRoundTrip(PageTurnMode.SLIDE)
    @Test fun scrollEpubLinkAndReturn() = linkRoundTrip(PageTurnMode.SCROLL)

    private fun linkRoundTrip(mode: PageTurnMode) {
        val file = File(ui.activity.cacheDir, "navigation.epub")
        ZipOutputStream(file.outputStream()).use { zip ->
            fun entry(name: String, text: String) {
                zip.putNextEntry(ZipEntry(name))
                zip.write(text.toByteArray())
                zip.closeEntry()
            }
            entry("mimetype", "application/epub+zip")
            entry("META-INF/container.xml", """<container><rootfiles><rootfile full-path="book.opf"/></rootfiles></container>""")
            entry("book.opf", """<package><metadata/><manifest>
                <item id="a" href="a.html" media-type="application/xhtml+xml"/>
                <item id="b" href="b.html" media-type="application/xhtml+xml"/>
                </manifest><spine><itemref idref="a"/><itemref idref="b"/></spine></package>""")
            entry("a.html", """<body><h1>目录</h1><p><a href="b.html#s">第二章　春日来信</a></p></body>""")
            entry("b.html", """<body><h1>第二章</h1><p>春天的第一场雨。</p><p id="s">从这里开始阅读。</p></body>""")
        }
        val visits = mutableListOf<Pair<Int, Int>>()
        val repo = LocalBookRepository(ui.activity)
        val book = kotlinx.coroutines.runBlocking {
            repo.importPrivateFromUri(android.net.Uri.fromFile(file), emptyList()).getOrThrow()
        }
        val config = ReaderTypographyConfig(turnMode = mode)
        ui.setContent {
            DengyeTheme(false, AccentLamp.MAPLE) {
                ReaderScreen(book = book, initialChapterIndex = null, typography = config, repository = repo,
                    bookAnnotations = emptyList(), bookBookmarks = emptyList(),
                    onTypographyChange = {}, onProgressSave = { ch, off, _ -> visits.add(ch to off) }, onUpsertAnnotation = {},
                    onDeleteAnnotation = {}, onToggleBookmark = { _, _, _, _ -> }, onDeleteBookmark = {},
                    onRecordReadingSeconds = {}, onBack = {}, onShowToast = {},
                    renderDispatcher = kotlinx.coroutines.Dispatchers.Main.immediate)
            }
        }
        ui.waitUntil(15000) { ui.onAllNodesWithContentDescription("阅读正文").fetchSemanticsNodes().isNotEmpty() }
        val body = ui.onNodeWithContentDescription("阅读正文")
        val size = body.fetchSemanticsNode().size
        val density = ui.activity.resources.displayMetrics.density
        val padding = density * config.horizontalMarginDp
        val pages = com.readingtogether.reader.reader.engine.PageLayoutEngine.getCachedPages(
            book.id, 0, size.width - padding * 2, size.height - (62 + config.verticalMarginDp * 2) * density,
            config, density, density, padding)
        val link = requireNotNull(pages).first().linkRegions.single()
        val target = requireNotNull(link.link.destination)
        assertEquals(1, target.chapterIndex)
        assertTrue(target.charOffset > 0)
        val y = 34 + config.verticalMarginDp + if (mode == PageTurnMode.SCROLL) 6 else 0
        body.performTouchInput { click(Offset(link.rect.centerX(), link.rect.centerY() + y * density)) }
        ui.waitUntil(15000) { visits.lastOrNull() == (1 to target.charOffset) }
        body.performTouchInput { click(Offset(center.x, 80 * density)) }
        ui.onNodeWithText("返回原处").assertIsDisplayed()
        ui.onNodeWithText("排版").assertIsDisplayed()
        if (mode == PageTurnMode.SIMULATION) shot("epub-compact-controls")
        ui.onNodeWithText("返回原处").performClick()
        ui.waitUntil(15000) { visits.lastOrNull() == (0 to 0) }
    }

    @Test fun numberedEpubBacklinkOpensTheNoteBubbleOnTap() {
        val file = File(ui.activity.cacheDir, "numbered-note.epub")
        ZipOutputStream(file.outputStream()).use { zip ->
            fun entry(name: String, text: String) {
                zip.putNextEntry(ZipEntry(name))
                zip.write(text.toByteArray())
                zip.closeEntry()
            }
            entry("mimetype", "application/epub+zip")
            entry("META-INF/container.xml", """<container><rootfiles><rootfile full-path="book.opf"/></rootfiles></container>""")
            entry("book.opf", """<package><metadata/><manifest>
                <item id="a" href="a.html" media-type="application/xhtml+xml"/>
                </manifest><spine><itemref idref="a"/></spine></package>""")
            entry("a.html", """<body><h1>第一章</h1><p>在桥边<sup><a id="fhzs1" href="a.html#zhushi1">〔1〕</a></sup>，远处亮起了一盏灯。</p>
                <p class="note">注释</p><p class="note1"><a id="zhushi1" href="a.html#fhzs1">〔1〕</a>　这里曾有一座木桥。</p></body>""")
        }
        val repo = LocalBookRepository(ui.activity)
        val book = kotlinx.coroutines.runBlocking {
            repo.importPrivateFromUri(android.net.Uri.fromFile(file), emptyList()).getOrThrow()
        }
        val config = ReaderTypographyConfig()
        ui.setContent {
            DengyeTheme(false, AccentLamp.MAPLE) {
                ReaderScreen(book = book, initialChapterIndex = null, typography = config, repository = repo,
                    bookAnnotations = emptyList(), bookBookmarks = emptyList(),
                    onTypographyChange = {}, onProgressSave = { _, _, _ -> }, onUpsertAnnotation = {},
                    onDeleteAnnotation = {}, onToggleBookmark = { _, _, _, _ -> }, onDeleteBookmark = {},
                    onRecordReadingSeconds = {}, onBack = {}, onShowToast = {},
                    renderDispatcher = kotlinx.coroutines.Dispatchers.Main.immediate)
            }
        }
        ui.waitUntil(15000) { ui.onAllNodesWithContentDescription("阅读正文").fetchSemanticsNodes().isNotEmpty() }
        val body = ui.onNodeWithContentDescription("阅读正文")
        val size = body.fetchSemanticsNode().size
        val density = ui.activity.resources.displayMetrics.density
        val padding = density * config.horizontalMarginDp
        val pages = com.readingtogether.reader.reader.engine.PageLayoutEngine.getCachedPages(
            book.id, 0, size.width - padding * 2, size.height - (62 + config.verticalMarginDp * 2) * density,
            config, density, density, padding)
        val badge = requireNotNull(pages).first().footnotes.single()
        body.performTouchInput { click(Offset(badge.centerX, badge.centerY + (34 + config.verticalMarginDp) * density)) }
        ui.onNodeWithText("这里曾有一座木桥。").assertIsDisplayed()
        shot("38-reader-note-bubble")
        ui.onNodeWithContentDescription("关闭注释").performClick()
        ui.onNodeWithText("这里曾有一座木桥。").assertDoesNotExist()
    }

    @Test fun shareThoughtRequiresExplicitChoice() {
        var shared = false
        var saved = false
        ui.setContent {
            DengyeTheme(false, AccentLamp.MAPLE) {
                NoteComposerSheet("春日", "序", "这段让我想到故乡",
                    com.readingtogether.reader.data.HighlightColor.LAMP,
                    com.readingtogether.reader.data.HighlightStyle.MARKER, true,
                    PaperTheme.PAPER, remember { HazeState() }, {},
                    onShare = { text, _, _, spoiler -> shared = text == "这段让我想到故乡" && spoiler }
                ) { _, _, _ -> saved = true }
            }
        }
        ui.onNodeWithText("保存").performClick()
        assertTrue(saved)
        assertFalse(shared)
        ui.onNodeWithContentDescription("分享到共读").performClick()
        ui.onNodeWithContentDescription("含剧透").performClick()
        shot("share-thought")
        ui.onNodeWithText("保存并分享").performClick()
        assertTrue(shared)
    }

    @Test fun peerThoughtIsVisibleWithoutRoundId() {
        val book = editorialBooks(ui.activity).first()
        val round = com.readingtogether.reader.data.CoReadRound("r", book.id, 1, "春读", "林", "林", "ACTIVE", 1)
        val peer = com.readingtogether.reader.data.CoReadAnnotation("n", book.id, "peer", "林", "林",
            0xff886644L, 0, "序", 0, 2, "春日", "这段让我想到故乡")
        ui.setContent {
            DengyeTheme(false, AccentLamp.MAPLE) {
                CoReadRoundDetailDrawer(true, book, listOf(round), round.id, listOf(peer), emptyList(),
                    {}, {}, {}, {}, {}, {})
            }
        }
        ui.onNodeWithText("想法").performClick()
        ui.onNodeWithText(peer.thoughtText).assertIsDisplayed()
        ui.onNodeWithText("还没有共读想法").assertDoesNotExist()
        shot("peer-thought")
    }

    @Test fun pdfAnnotationOffersNoteOnlyAndWholeMarkDeletion() {
        var deleted = false
        var saved: String? = null
        ui.setContent {
            DengyeTheme(false, AccentLamp.MAPLE) {
                NoteComposerSheet("这是选中的文字", "第 6 页", "这是一条想法",
                    com.readingtogether.reader.data.HighlightColor.LAMP,
                    com.readingtogether.reader.data.HighlightStyle.MARKER, true,
                    PaperTheme.PAPER, remember { HazeState() }, {}, { deleted = true }) { note, _, _ -> saved = note }
            }
        }
        ui.onNodeWithText("删除").performClick()
        ui.onNodeWithText("仅删除想法").assertIsDisplayed()
        shot("40-pdf-delete")
        ui.onNodeWithText("取消").performClick()
        assertFalse(deleted)
        ui.onNodeWithText("删除").performClick()
        ui.onNodeWithText("仅删除想法").performClick()
        assertEquals("", saved)
        assertFalse(deleted)
        ui.onNodeWithText("删除整条").performClick()
        assertTrue(deleted)
    }

    @Test fun uploaderCanEditTheBookWithoutCuratingOrDeletingIt() {
        val book = editorialBooks(ui.activity).first().copy(uploadedBy = "member")
        val user = ReaderUiState(books = listOf(book), currentUserId = "member",
            serverBaseUrl = "https://example.invalid", authToken = "fixture")
        var savedTitle = ""
        var savedIntro = ""
        ui.setContent {
            DengyeTheme(false, AccentLamp.MAPLE) {
                AdminBookManageSheet(visible = user.canEditBook(book), book = book, canManage = user.canManageBook(book),
                    stagedCoverBytes = null, isBusy = false, hazeState = remember { HazeState() },
                    onPickCover = {}, onDismiss = {}, onDelete = { fail("Cannot delete") },
                    onSave = { title, _, _, _, _, intro, _ -> savedTitle = title; savedIntro = intro })
            }
        }
        ui.onNodeWithText("设为共读精选").assertDoesNotExist()
        ui.onNodeWithText("删除此书").assertDoesNotExist()
        ui.onNodeWithContentDescription("书名").performTextReplacement("雨中来信")
        ui.onNodeWithContentDescription("简介").performTextReplacement("一封来自远方的信。")
        shot("42-uploader-edit")
        ui.onNodeWithText("保存修改").performScrollTo().performClick()
        assertEquals("雨中来信", savedTitle)
        assertEquals("一封来自远方的信。", savedIntro)
    }

    @Test fun batchUploadNeedsExplicitConfirmation() {
        var confirmed = false
        val files = listOf("纸灯小径.epub", "远山札记.pdf", "蓝色花园.txt").map {
            com.readingtogether.reader.data.UploadFile(android.net.Uri.parse("content://test/$it"), it)
        }
        ui.setContent {
            DengyeTheme(false, AccentLamp.MAPLE) {
                UploadBookSheet(true, remember { HazeState() }, files, null, null, null,
                    onPickFile = {}, onScrapeInfo = {}, onDismiss = {},
                    onPublish = { _, _, _, _, _ -> confirmed = true })
            }
        }
        ui.onNodeWithText("远山札记.pdf").assertIsDisplayed()
        ui.onNodeWithContentDescription("书名").assertDoesNotExist()
        val publish = ui.onNodeWithText("确认发布 3 本到公共书库")
        shot("41-batch-publish")
        assertFalse(confirmed)
        publish.performClick()
        assertTrue(confirmed)
    }

    @Test fun pdfMarksRemainAlignedAcrossCropZoomAndPan() {
        val view = PdfViewport().apply {
            size = androidx.compose.ui.geometry.Size(720f, 1584f)
            aspect = 2f / 3f
        }
        val full = androidx.compose.ui.geometry.Rect(0f, 0f, 1f, 1f)
        val crop = androidx.compose.ui.geometry.Rect(.1f, .12f, .9f, .92f)
        val origin = view.original(Offset(180f, 792f), full)
        val trimmed = view.project(origin, crop)
        assertEquals(135f, trimmed.x, .01f)
        assertEquals(765f, trimmed.y, .01f)
        view.transform(2f, trimmed, Offset(45f, 30f))
        val zoomed = view.project(origin, crop)
        assertEquals(180f, zoomed.x, .01f)
        assertEquals(795f, zoomed.y, .01f)
        assertTrue((view.original(zoomed, crop) - origin).getDistance() < .0001f)
    }

    @Test fun longPressQuotesPdfTextWithoutTurningOrOpeningChrome() {
        val path = System.getenv("VRESO_SAMPLE_PDF")?.takeIf { it.isNotBlank() } ?: return
        val frame = PdfFrame(Bitmap.createBitmap(360, 510, Bitmap.Config.ARGB_8888))
        val viewport = PdfViewport()
        var quote by mutableStateOf<com.readingtogether.reader.data.BookAnnotation?>(null)
        var tapped = false
        val layer = kotlinx.coroutines.runBlocking { readPdfText(ui.activity, path, 12) }
        val point = layer.glyphs.first { it.text.last() in '一'..'鿿' }.bounds.center
        ui.setContent {
            PdfPageSurface(frame, viewport, 12, "text", true, false, emptyList(), null,
                Modifier.fillMaxSize(), onTurn = { tapped = true }, onTap = { tapped = true }, onMark = {},
                onSelect = {}, path = path, onQuote = { quote = it })
        }
        ui.onNodeWithContentDescription("PDF 第 13 页").performTouchInput {
            longClick(viewport.project(point, frame.crop))
        }
        ui.waitUntil(12000) { quote != null }
        assertFalse(tapped)
        assertEquals(layer.select("text", 12, point, point)?.quoteText, quote?.quoteText)
    }

    private fun rightEdgePdf(): File {
        val pdf = File(ui.activity.cacheDir, "underline.pdf")
        com.tom_roush.pdfbox.android.PDFBoxResourceLoader.init(ui.activity)
        com.tom_roush.pdfbox.pdmodel.PDDocument().use { doc ->
            val page = com.tom_roush.pdfbox.pdmodel.PDPage()
            doc.addPage(page)
            doc.addPage(com.tom_roush.pdfbox.pdmodel.PDPage())
            com.tom_roush.pdfbox.pdmodel.PDPageContentStream(doc, page).use { out ->
                out.beginText()
                out.setFont(com.tom_roush.pdfbox.pdmodel.font.PDType1Font.HELVETICA, 14f)
                out.newLineAtOffset(492f, 400f)
                out.showText("A note")
                out.endText()
            }
            doc.save(pdf)
        }
        return pdf
    }

    @Test fun pdfUnderlineNearPageEdgeOpensNoteInsteadOfTurning() {
        val pdf = rightEdgePdf()
        val layer = kotlinx.coroutines.runBlocking { readPdfText(ui.activity, pdf.path, 0) }
        val point = layer.glyphs.first().bounds.center
        val mark = requireNotNull(layer.select("pdf", 0, point, point))
            .copy(noteText = "想法", style = com.readingtogether.reader.data.HighlightStyle.UNDERLINE)
        val frame = PdfFrame(Bitmap.createBitmap(612, 792, Bitmap.Config.ARGB_8888))
        val viewport = PdfViewport()
        var hit: String? = null
        ui.setContent {
            PdfPageSurface(frame, viewport, 0, "pdf", true, false, listOf(mark), null,
                Modifier.fillMaxSize(), onTurn = { hit = "turn" }, onTap = { hit = "tap $it" },
                onMark = {}, onSelect = { hit = it.id }, path = pdf.path)
        }
        val node = ui.onNodeWithContentDescription("PDF 第 1 页")
        val line = viewport.project(layer.boxes(mark).single().bottomCenter, frame.crop)
        node.performTouchInput { click(line - Offset(0f, 2f)) }
        ui.waitUntil(4000) { hit != null }
        assertEquals(mark.id, hit)
        hit = null
        node.performTouchInput { click(line + Offset(0f, 5.dp.toPx())) }
        ui.waitUntil(4000) { hit != null }
        assertEquals(mark.id, hit)
    }

    @Test fun pdfUnderlineAdjustSaveAndDeleteWithoutPageTurn() {
        val pdf = rightEdgePdf()
        val book = editorialBooks(ui.activity).first()
        val glyphCount = kotlinx.coroutines.runBlocking { readPdfText(ui.activity, pdf.path, 0) }.glyphs.size
        val document = ReaderDocument(book.id, book.title, book.author, emptyList(),
            format = "PDF", sourceFilePath = pdf.path, totalPageCount = 2)
        val marks = mutableStateListOf<com.readingtogether.reader.data.BookAnnotation>()
        var page = 0
        ui.setContent {
            DengyeTheme(false, AccentLamp.MAPLE) {
                PdfReaderView(book, document, 0, ReaderTypographyConfig(), marks.toList(),
                    onUpsertAnnotation = { mark -> marks.removeAll { it.id == mark.id }; marks.add(mark) },
                    onDeleteAnnotation = { id -> marks.removeAll { it.id == id } },
                    bookBookmarks = emptyList(), bookStatSummary = BookReadingStatSummary(), sessionSeconds = 0,
                    onRefreshBookStats = {}, onPageReadable = {}, onProgressSave = { p, _, _ -> page = p },
                    onToggleBookmark = { _, _, _, _ -> }, onDeleteBookmark = {}, onBack = {},
                    // Robolectric lacks Android's native PdfRenderer. Use the fixture's page
                    // geometry and baseline, leaving real PDFBox extraction and all UI intact.
                    openPages = { object : PdfPageSource {
                        override val pageCount = 2
                        override suspend fun renderPage(index: Int, targetWidthPx: Int, cropMargins: Boolean): PdfFrame {
                            val bitmap = Bitmap.createBitmap(612, 792, Bitmap.Config.ARGB_8888)
                            bitmap.eraseColor(android.graphics.Color.WHITE)
                            if (index == 0) android.graphics.Canvas(bitmap).drawText("A note", 492f, 392f,
                                android.graphics.Paint().apply { textSize = 14f })
                            return PdfFrame(bitmap)
                        }
                        override suspend fun close() = Unit
                    } })
            }
        }
        val label = "PDF 第 1 页"
        ui.waitUntil(10000) { ui.onAllNodesWithContentDescription(label).fetchSemanticsNodes().isNotEmpty() }
        val surface = ui.onNodeWithContentDescription(label)
        surface.performTouchInput { longClick(center.copy(x = width * .83f, y = center.y - width * .012f)) }
        ui.waitUntil(6000) { ui.onAllNodesWithText("划线").fetchSemanticsNodes().isNotEmpty() }
        surface.performTouchInput {
            val end = center.copy(x = width * .87f)
            swipe(end, end - Offset(width * .035f, 0f))
        }
        ui.waitForIdle()
        shot("41-pdf-selection")
        ui.onNodeWithText("划线").performClick()
        ui.waitForIdle()
        assertTrue(marks.single().endOffset < glyphCount)
        surface.performTouchInput { click(center.copy(x = width * .82f, y = center.y + 4.dp.toPx())) }
        ui.onNodeWithText("删除").performTouchInput { click() }
        ui.onNodeWithText("确认删除").performTouchInput { click() }
        ui.runOnIdle { assertTrue(marks.isEmpty()); assertEquals(0, page) }
        surface.performTouchInput { click(center.copy(x = width * .82f)) }
        ui.waitUntil(5000) { page == 1 }
    }

    @Test fun scannedPageSwipesZoomsAndStoresMarksInPageCoordinates() {
        val frame = PdfFrame(Bitmap.createBitmap(360, 540, Bitmap.Config.ARGB_8888).apply {
            eraseColor(android.graphics.Color.WHITE)
            val paint = android.graphics.Paint().apply { textSize = 16f }
            android.graphics.Canvas(this).drawText("A scanned page", 76f, 270f, paint)
        })
        val viewport = PdfViewport()
        var page by mutableIntStateOf(0)
        var drawing by mutableStateOf(false)
        var mark by mutableStateOf<com.readingtogether.reader.data.BookAnnotation?>(null)
        var picked: String? = null
        ui.setContent {
            PdfPageSurface(frame, viewport, page, "test", true, drawing, listOfNotNull(mark), null,
                Modifier.fillMaxSize(), onTurn = { page += it }, onTap = {}, onMark = { mark = it },
                onSelect = { picked = it.id })
        }
        fun pageNode() = ui.onNodeWithContentDescription("PDF 第 ${page + 1} 页")
        pageNode().performTouchInput { swipeLeft() }
        ui.runOnIdle { assertEquals(1, page) }
        pageNode().performTouchInput { swipeRight() }
        ui.runOnIdle { assertEquals(0, page) }
        pageNode().performTouchInput { doubleClick(center) }
        ui.runOnIdle { assertTrue(viewport.scale > 1f) }
        pageNode().performTouchInput {
            down(0, center - Offset(160f, 0f))
            down(1, center + Offset(160f, 0f))
            updatePointerTo(0, center - Offset(80f, 0f))
            updatePointerTo(1, center + Offset(80f, 0f))
            move()
            up(1)
            up(0)
        }
        ui.runOnIdle { assertTrue(viewport.scale < 1.5f); viewport.reset(); drawing = true }
        pageNode().performTouchInput { swipe(center.copy(x = width * .2f), center.copy(x = width * .8f)) }
        ui.runOnIdle {
            val saved = requireNotNull(mark)
            assertTrue(saved.isAnchored)
            assertEquals(0, saved.chapterIndex)
            val line = requireNotNull(saved.pdfLine())
            assertEquals(.2f, line.first.x, .015f)
            assertEquals(.8f, line.second.x, .015f)
            assertEquals(.5f, line.first.y, .015f)
            drawing = false
        }
        pageNode().performTouchInput { click(center) }
        ui.waitUntil(3000) { picked != null }
        assertEquals(mark?.id, picked)
    }

    @Test fun actualReaderHierarchy() {
        val doc = ReaderDocument("fixture-reader", "纸灯小径", "林舟",
            (0..7).map { n ->
                ParsedChapter(n, "第${n + 1}章", listOf(ReaderBlock.Paragraph("灯下的纸页，静静地等待一行文字。")), 14)
            },
            tocNodes = listOf(TocNode("第一卷 · 春日", 0, 0, true),
                TocNode("第一部 · 渡口", 0, 1, true), TocNode("第一章　纸上的风", 0, 2),
                TocNode("第二章　灯火之间", 1, 2), TocNode("第三章　旧日信封", 2, 2),
                TocNode("第二部 · 旅途", 3, 1, true), TocNode("第四章　路边花园", 3, 2),
                TocNode("第二卷 · 秋夜", 4, 0, true), TocNode("第五章　静夜", 4, 1)))
        ui.setContent {
            DengyeTheme(false, AccentLamp.MAPLE) {
                Box(Modifier.fillMaxSize().background(PaperTheme.PAPER.bgColor)) {
                    ReaderLibraryDrawer(doc = doc, allowCoRead = false, onSearch = {}, currentChapterIdx = 1,
                        annotations = emptyList(), coReadAnnotations = emptyList(), coReadEnabled = false,
                        bookmarks = emptyList(), paper = PaperTheme.PAPER, hazeState = remember { HazeState() },
                        onToggleCoRead = {}, onSelectChapter = {}, onJumpToAnnotation = {}, onDeleteAnnotation = {},
                        onJumpToCoRead = {}, onJumpToBookmark = {}, onDeleteBookmark = {}, onClose = {})
                }
            }
        }
        ui.onNodeWithText("第二章　灯火之间").assertIsDisplayed()
        ui.onNodeWithText("第五章　静夜").assertDoesNotExist()
        shot("06-reader-toc")
    }

    @Test fun actualBrandMotionRepresentativeFrames() {
        var fraction by mutableFloatStateOf(.36f)
        ui.setContent {
            DengyeTheme(false, AccentLamp.MAPLE) { VersoBrandFrame(fraction, isDark = false) }
        }
        shot("07-brand-unfold")
        ui.runOnIdle { fraction = .78f }
        ui.onNodeWithText("Verso").assertIsDisplayed()
        shot("08-brand-finish")
    }
    @Test fun actualBrandPlaybackRevealsTheRealShelf() {
        val fixture = editorialBooks(ui.activity)
        var finished by mutableStateOf(false)
        ui.mainClock.autoAdvance = false
        try {
            ui.setContent {
                DengyeTheme(false, AccentLamp.MAPLE) {
                    Box(Modifier.fillMaxSize()) {
                        EditorialBrowsePreview(AppTab.SHELF) {
                            ShelfScreen(ReaderUiState(books = fixture), {}, {}, {}, {}, {}, {}, {}, {}, {})
                        }
                        if (!finished) DengyeSplashOverlay(false, onProgressChanged = {}, onFinished = { finished = true })
                    }
                }
            }
            ui.mainClock.advanceTimeByFrame()
            // Native screenshots of the actual timeline, including the real shelf
            // uncovered at the end; no animation is drawn from a separate mockup.
            repeat(19) { frame ->
                ui.mainClock.advanceTimeBy(80L)
                if (!System.getenv("VRESO_RENDER_MOTION").isNullOrBlank()) {
                    shot("motion-${frame.toString().padStart(2, '0')}")
                }
            }
            ui.mainClock.advanceTimeBy(200L)
        } finally { ui.mainClock.autoAdvance = true }
        ui.waitForIdle()
        ui.runOnIdle { assertTrue("Opening animation finished", finished) }
        ui.onAllNodesWithText("纸灯小径").onFirst().assertIsDisplayed()
    }

    @Test fun actualProfileAndReadingStats() {
        val stats = ProfileReadingStats(localSeconds = 8175, streakDays = 6,
            totalAnnotations = 18, totalNotes = 5, heatmapLevels = List(84) { i ->
                if (i < 33) listOf(0, 2, 1, 3, 0, 4, 2, 0, 1)[i % 9] else 0
            })
        val books = editorialBooks(ui.activity).take(2).mapIndexed { index, book ->
            book.copy(isRemoteBook = false, isPrivateImport = true, inShelf = true,
                wereadBookId = "synthetic-review-edition-$index")
        }
        val times = mapOf(books[0].id to com.readingtogether.reader.data.BookReadingTime(8175, 3650),
            books[1].id to com.readingtogether.reader.data.BookReadingTime(0, 7200))
        var removed by mutableStateOf(false)
        ui.setContent {
            DengyeTheme(false, AccentLamp.MAPLE) {
                EditorialBrowsePreview(AppTab.PROFILE) {
                    ProfileScreen(ReaderUiState(profileDeviceHistory = stats,
                        books = books.mapIndexed { index, book -> if (index == 1 && removed) book.copy(inShelf = false) else book },
                        profileDeviceBookTimes = times, serverBaseUrl = "https://example.invalid"),
                        onOpenAuth = {}, onOpenSettings = {}, onPickAvatar = {}, onSyncCloud = {},
                        onSyncWeRead = {}, onOpenWeReadConfig = {})
                }
            }
        }
        fun duration(hours: Double) = String.format(java.util.Locale.getDefault(), "%.1f 小时", hours)
        ui.onNodeWithText("最近十二周").assertIsDisplayed()
        ui.onNodeWithText(duration(8175 / 3600.0)).assertIsDisplayed()
        ui.onNodeWithText(duration((3650 + 7200) / 3600.0)).assertIsDisplayed()
        shot("09-profile")
        shot("26-profile-before-removal")
        // Same exact persisted synthetic map; only the actual shelf relation changes.
        // This exercises production's computed state and ProfileScreen, not a drawn mock.
        ui.runOnIdle { removed = true }
        ui.onNodeWithText(duration(8175 / 3600.0)).assertIsDisplayed()
        ui.onNodeWithText(duration(3650 / 3600.0)).assertIsDisplayed()
        ui.onNodeWithText(duration((3650 + 7200) / 3600.0)).assertDoesNotExist()
        shot("27-profile-after-removal")
    }

    @Test fun actualCompactSettingsIndex() {
        ui.setContent {
            DengyeTheme(false, AccentLamp.MAPLE) {
                SettingsScreen(state = ReaderUiState(), onBack = {}, onOpenAuth = {}, onTestServer = {},
                    onSaveServerUrl = {}, onSyncCloud = {}, onOpenWeReadConfig = {}, onSyncWeRead = {},
                    onSelectThemeMode = {}, onSelectAccent = {}, onToggleDefaultCoread = {}, onToggleLaunchAnimation = {},
                    onOpenRoles = {}, onLoadInviteCode = {}, onSaveInviteCode = {}, onClearCache = {}, onOpenProfile = {})
            }
        }
        ui.onNodeWithText("存储与关于").assertIsDisplayed()
        shot("10-settings")
        ui.onNodeWithText("阅读外观").performClick()
        ui.onNodeWithText("强调色").assertIsDisplayed()
        shot("11-appearance")
    }

    @Test fun actualAuthWithHiddenDefaultAddress() {
        ui.setContent {
            DengyeTheme(false, AccentLamp.MAPLE) {
                AuthScreen("https://reader.invalid", false, false, null, null,
                    onTestServer = {}, onLogin = { _, _, _ -> }, onRegister = { _, _, _, _, _ -> }, onDismiss = {})
            }
        }
        ui.onNodeWithText("服务器地址").assertDoesNotExist()
        shot("12-auth")
    }

    @Test fun actualDarkShelf() {
        val fixture = editorialBooks(ui.activity)
        ui.setContent {
            DengyeTheme(true, AccentLamp.MAPLE) {
                EditorialBrowsePreview(AppTab.SHELF) {
                    ShelfScreen(ReaderUiState(books = fixture), {}, {}, {}, {}, {}, {}, {}, {}, {})
                }
            }
        }
        awaitCover(fixture.first().title)
        shot("13-dark-shelf")
    }

    @Test fun actualDarkCatalogue() {
        val fixture = editorialBooks(ui.activity)
        ui.setContent {
            DengyeTheme(true, AccentLamp.MAPLE) {
                EditorialBrowsePreview(AppTab.LIBRARY) {
                    LibraryScreen(ReaderUiState(books = fixture, authToken = "fixture-no-network",
                        serverBaseUrl = "https://example.invalid", isAdmin = true, activeTab = AppTab.LIBRARY),
                        onQueryChange = {}, onSelectCategory = {}, onOpenDetail = {}, onToggleShelf = {})
                }
            }
        }
        awaitCover(fixture.first().title)
        shot("14-dark-library")
    }

}
