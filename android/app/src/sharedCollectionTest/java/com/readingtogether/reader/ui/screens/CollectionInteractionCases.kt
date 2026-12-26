package com.readingtogether.reader.ui.screens

import androidx.compose.runtime.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import com.readingtogether.reader.data.AppTab
import com.readingtogether.reader.ui.components.FloatingGlassTabBar
import com.readingtogether.reader.ui.components.LocalLiquidInkCompositionProbe
import ui.feice.mochi.effect.glass.mochiBackdropSource
import ui.feice.mochi.effect.glass.MochiBackdrop
import ui.feice.mochi.effect.glass.rememberMochiBackdrop
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import com.readingtogether.reader.data.BookItem
import com.readingtogether.reader.data.ChapterPreview
import com.readingtogether.reader.data.ReaderUiState
import com.readingtogether.reader.ui.theme.AccentLamp
import com.readingtogether.reader.ui.theme.DengyeTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

abstract class CollectionInteractionCases {
    @get:Rule val screen = createComposeRule()

    private fun book(id: String, title: String, local: Boolean) = BookItem(
        id = id, title = title, author = "作者", publisher = "测试出版社", words = "100 字", category = "文学",
        kicker = "", bgTop = Color.DarkGray, bgBottom = Color.Black, spineBg = Color.DarkGray, aura = Color.Gray,
        inShelf = true, progress = 0f, lastRead = "", intro = "书籍简介", isPrivateImport = local, isRemoteBook = !local
    )

    private val local = book("local-test", "私藏札记", true)
    private val shared = book("store-test", "公开书目", false).copy(uploadedBy = "fixture-admin")

    @Test fun liquidBarSupportsLabeledClicksAndDragToReleaseWithoutChangingTabOrder() {
        var current by mutableStateOf(AppTab.SHELF)
        screen.setContent {
            DengyeTheme(false, AccentLamp.MAPLE) {
                val backdrop = rememberMochiBackdrop(Color.White)
                Box(Modifier.fillMaxSize()) {
                    Box(Modifier.fillMaxSize().mochiBackdropSource(backdrop).background(Color.White))
                    FloatingGlassTabBar(current, { current.ordinal.toFloat() }, backdrop,
                        onSelect = { current = it }, modifier = Modifier.align(Alignment.BottomCenter).testTag("liquid-nav"))
                }
            }
        }
        screen.onNodeWithText("书架").assertIsSelected()
        screen.onNodeWithText("书库").performClick().assertIsSelected()
        screen.onNodeWithText("我的").performClick().assertIsSelected()
        screen.onNodeWithTag("liquid-nav").performTouchInput {
            swipe(Offset(width * .76f, height * .35f), Offset(width * .24f, height * .35f), durationMillis = 420)
        }
        screen.onNodeWithText("书架").assertIsSelected()
        screen.runOnIdle { assertEquals(AppTab.SHELF, current) }
    }

    @Test fun subDetentPagerFramesDoNotRecomposeNavigationInkEachFrame() {
        var progress by mutableFloatStateOf(.04f)
        val inkCompositions = java.util.concurrent.atomic.AtomicInteger(0)
        screen.setContent {
            DengyeTheme(false, AccentLamp.MAPLE) {
                val backdrop = rememberMochiBackdrop(Color.White)
                CompositionLocalProvider(LocalLiquidInkCompositionProbe provides { inkCompositions.incrementAndGet(); Unit }) {
                    Box(Modifier.fillMaxSize()) {
                        Box(Modifier.fillMaxSize().mochiBackdropSource(backdrop).background(Color.White))
                        FloatingGlassTabBar(AppTab.SHELF, { progress }, backdrop, onSelect = {},
                            modifier = Modifier.align(Alignment.BottomCenter), pagerIsMoving = { true })
                    }
                }
            }
        }
        screen.waitForIdle()
        val before = inkCompositions.get()
        assertTrue("Native composition probe must be attached", before > 0)
        // Ten distinct real Compose state updates all in the same detent;
        // lens geometry still reads the current value through draw/layout.
        repeat(10) { n ->
            screen.runOnIdle { progress = .05f + n * .035f }
            screen.waitForIdle()
        }
        val during = inkCompositions.get() - before
        assertTrue("Sub-detent motion should not recompose the label row per frame (actual: $during)", during <= 2)
        screen.onNodeWithText("书架").assertIsSelected()
    }

    @Test fun capturedCollectionsNeverExposeTheirSourceToRecordedSearchAndMenuControls() {
        var capture by mutableStateOf(false)
        var current by mutableStateOf(AppTab.SHELF)
        val observations = mutableListOf<Pair<String, MochiBackdrop?>>()
        screen.setContent {
            DengyeTheme(false, AccentLamp.MAPLE) {
                val shelf = rememberMochiBackdrop(Color.White)
                val library = rememberMochiBackdrop(Color.White)
                CompositionLocalProvider(LocalCollectionControlBackdropProbe provides { label, source ->
                    observations += label to source
                }) {
                    Box(Modifier.fillMaxSize()) {
                        if (current == AppTab.SHELF) {
                            ShelfScreen(ReaderUiState(books = listOf(local, shared)), {}, {}, {}, {}, {}, {}, {}, {}, {},
                                sharedBackdrop = shelf, captureBackdrop = capture)
                        } else {
                            LibraryScreen(ReaderUiState(books = listOf(local, shared), activeTab = AppTab.LIBRARY,
                                serverBaseUrl = "https://example.invalid", authToken = "fixture", isAdmin = true,
                                currentUserId = "fixture-admin"),
                                onQueryChange = {}, onSelectCategory = {}, onOpenDetail = {}, onToggleShelf = {},
                                sharedBackdrop = library, captureBackdrop = capture)
                        }
                        FloatingGlassTabBar(current, { current.ordinal.toFloat() },
                            if (current == AppTab.SHELF) shelf else library,
                            onSelect = { current = it }, modifier = Modifier.align(Alignment.BottomCenter))
                    }
                }
            }
        }
        // Activate the same capture gate used by the real launch reveal.
        // An uncaptured search is safe; the page's own source must remain
        // inaccessible to controls even after recording becomes active.
        screen.waitForIdle()
        screen.runOnIdle {
            assertTrue(observations.any { it.first == "搜索书架中的书名、作者" })
            capture = true
        }
        screen.waitForIdle()
        screen.runOnIdle {
            assertTrue("Actual shelf search must be composed", observations.any {
                it.first == "搜索书架中的书名、作者"
            })
            assertTrue("Captured shelf controls must never sample their own source: $observations",
                observations.all { it.second == null })
        }
        screen.onNodeWithContentDescription("排序与书架显示").performClick()
        screen.onNodeWithText("按书名排序").performClick()
        screen.runOnIdle { observations.clear(); current = AppTab.LIBRARY }
        screen.waitForIdle()
        screen.runOnIdle {
            assertTrue(observations.any { it.first == "搜索公共书名、作者或译者" })
            assertTrue(observations.any { it.first == "更多书目操作" })
            assertTrue("Captured catalog controls must never sample their own source: $observations",
                observations.all { it.second == null })
        }
        screen.onNodeWithContentDescription("更多书目操作").performClick()
        screen.onNodeWithText("管理书目").performClick()
        // The capture can tear down while another screen covers the page.
        screen.runOnIdle { capture = false }
        screen.waitForIdle()
        screen.runOnIdle { capture = true }
        screen.waitForIdle()
        screen.onNodeWithContentDescription(shared.title).assertIsDisplayed()
    }

    @Test fun shelfImportOffersRetryThenShowsTheRightBookWithoutPublishingOrEnteringReader() {
        var state by mutableStateOf(ReaderUiState())
        var picks = 0
        var opened: String? = null
        screen.setContent {
            DengyeTheme(false, AccentLamp.MAPLE) {
                ShelfScreen(state, onSetFilter = {}, onOpenDetail = { opened = it },
                    onQuickRead = { error("Shelf import must not auto-enter the reader UI") },
                    onImportLocalBook = {
                        picks++
                        state = if (picks == 1) state.copy(shelfImportFeedback = "无法识别文件格式", shelfImportFailed = true)
                        else state.copy(books = listOf(local), shelfImportFeedback = "已加入本机书架", shelfImportFailed = false,
                            shelfImportedBookId = local.id)
                    }, onOpenCustomize = {}, onEnterManage = {}, onExitManage = {}, onToggleSelectBook = {}, onToggleSelectAll = {},
                    onOpenAuth = { error("Offline import never requires login") },
                    onDismissImportFeedback = { state = state.copy(shelfImportFeedback = null, shelfImportedBookId = null) })
            }
        }
        screen.onNodeWithContentDescription("导入本地书籍，仅保存在此设备").performClick()
        screen.onNodeWithText("无法识别文件格式").assertExists()
        screen.onNodeWithText("重新选择文件").performScrollTo().performClick()
        screen.onNodeWithText("已加入本机书架").assertExists()
        screen.runOnIdle { assertEquals(2, picks); assertNull(opened) }
        screen.onNodeWithText("查看书目").performScrollTo().performClick()
        screen.runOnIdle { assertEquals(local.id, opened) }
        screen.onNodeWithContentDescription("关闭导入提示").performClick()
        screen.onNodeWithText("已加入本机书架").assertDoesNotExist()
    }

    @Test fun catalogueSearchCannotRevealPrivateShelfFilesAndClearingRestoresPublicRows() {
        var state by mutableStateOf(ReaderUiState(books = listOf(local, shared), serverBaseUrl = "https://example.invalid", authToken = "fixture"))
        var opened: String? = null
        screen.setContent {
            DengyeTheme(true, AccentLamp.MAPLE) {
                LibraryScreen(state, onQueryChange = { state = state.copy(libQuery = it) },
                    onSelectCategory = { state = state.copy(libCategory = it) },
                    onOpenDetail = { opened = it }, onToggleShelf = {})
            }
        }
        screen.onNode(hasSetTextAction()).performTextInput(local.title)
        screen.onNodeWithText("没有找到书籍").assertExists()
        screen.onNodeWithContentDescription(local.title).assertDoesNotExist()
        screen.onNodeWithText("清除筛选").performScrollTo().performClick()
        screen.onNodeWithContentDescription(shared.title).performScrollTo().performClick()
        screen.runOnIdle { assertEquals(shared.id, opened) }
    }

    @Test fun shelfFiltersAndSortingWorkInPlaceAndSelectAllUsesOnlyVisibleBooks() {
        var state by mutableStateOf(ReaderUiState(books = listOf(local, shared)))
        var selected = emptyList<String>()
        screen.setContent {
            DengyeTheme(false, AccentLamp.MAPLE) {
                ShelfScreen(state, onSetFilter = { state = state.copy(shelfFilter = it) },
                    onOpenDetail = {}, onQuickRead = {}, onImportLocalBook = {}, onOpenCustomize = {},
                    onEnterManage = { state = state.copy(isManagingShelf = true) },
                    onExitManage = { state = state.copy(isManagingShelf = false) }, onToggleSelectBook = {},
                    onToggleSelectAll = { selected = it }, onShelfSort = { state = state.copy(shelfSortBy = it) })
            }
        }
        screen.onNodeWithText("本机").performScrollTo().performClick()
        screen.onNodeWithContentDescription("排序与书架显示").performClick()
        screen.onNodeWithText("按书名排序").performClick()
        screen.runOnIdle { assertEquals("local", state.shelfFilter); assertEquals("title", state.shelfSortBy) }
        screen.onNodeWithText("选择").performClick()
        screen.onNodeWithText("全选").performClick()
        screen.runOnIdle { assertEquals(listOf(local.id), selected) }
        screen.onNodeWithText("完成").performClick()
        screen.onNode(hasSetTextAction()).performTextInput("不存在")
        screen.onNodeWithText("查看全部").performScrollTo().performClick()
        screen.runOnIdle { assertEquals("all", state.shelfFilter) }
    }

    @Test fun shelfShowsThreeRectangularCoversEarlyAndMigratesOldSpineViewToThumbnailList() {
        val books = (1..9).map { local.copy(id = "shelf-$it", title = "书籍 $it") }
        var state by mutableStateOf(ReaderUiState(books = books))
        var opened: String? = null
        screen.setContent {
            DengyeTheme(false, AccentLamp.MAPLE) {
                ShelfScreen(state, onSetFilter = {}, onOpenDetail = { opened = it }, onQuickRead = {},
                    onImportLocalBook = {}, onOpenCustomize = {}, onEnterManage = {}, onExitManage = {},
                    onToggleSelectBook = {}, onToggleSelectAll = {}, onSetShelfMode = { state = state.copy(shelfViewMode = it) })
            }
        }
        val root = screen.onRoot().fetchSemanticsNode().boundsInRoot
        val title = screen.onNodeWithText("书架").fetchSemanticsNode().boundsInRoot
        assertTrue("The shelf navigation title stays genuinely centred, independently of side buttons",
            kotlin.math.abs(title.center.x - root.center.x) <= root.width * .025f)
        val row = screen.onNodeWithTag("shelf-covers-shelf-1").fetchSemanticsNode().boundsInRoot
        assertTrue("First populated shelf row should start near the first quarter, not mid-screen", row.top <= root.height * .35f)
        val covers = (1..3).map { n ->
            screen.onNodeWithTag("shelf-cover-shelf-$n", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        }
        assertTrue(covers.zipWithNext().all { (left, right) -> left.right < right.left && kotlin.math.abs(left.top - right.top) <= 1f })
        assertTrue(covers.all { kotlin.math.abs(it.width / it.height - 2f / 3f) < .02f })
        screen.onNodeWithContentDescription("排序与书架显示").performClick()
        screen.onNodeWithText("切换为列表").performClick()
        screen.onNodeWithTag("shelf-list-shelf-1").performClick()
        screen.runOnIdle { assertEquals("spine", state.shelfViewMode); assertEquals("shelf-1", opened) }
    }

    @Test fun publicAdminDropdownUsesTheSelectedPublicBookWithoutExposingPrivateData() {
        var target: String? = null
        screen.setContent {
            DengyeTheme(false, AccentLamp.MAPLE) {
                LibraryScreen(ReaderUiState(books = listOf(local, shared), serverBaseUrl = "https://example.invalid",
                    authToken = "fixture", isAdmin = true, currentUserId = "fixture-admin"), onQueryChange = {}, onSelectCategory = {},
                    onOpenDetail = {}, onToggleShelf = {}, onManageBook = { target = it })
            }
        }
        val root = screen.onRoot().fetchSemanticsNode().boundsInRoot
        val title = screen.onNodeWithText("书库").fetchSemanticsNode().boundsInRoot
        assertTrue("Catalogue title remains centred with refresh and upload on its sides",
            kotlin.math.abs(title.center.x - root.center.x) <= root.width * .025f)
        screen.onNodeWithContentDescription("更多书目操作").performClick()
        screen.onNodeWithText("管理书目").performClick()
        screen.runOnIdle { assertEquals(shared.id, target) }
        screen.onNodeWithContentDescription(local.title).assertDoesNotExist()
    }

    @Test fun nestedDetailContentsExpandIndependentlyAndRememberChildState() {
        var read: Int? = null
        val chapters = listOf(
            ChapterPreview("第一卷", 0, 0, 0, true),
            ChapterPreview("第一部", 0, 1, 0, true),
            ChapterPreview("甲章", 2, 2, 3),
            ChapterPreview("乙章", 0, 2, 4),
            ChapterPreview("第二部", 0, 1, 0, true),
            ChapterPreview("丙章", 0, 2, 5),
            ChapterPreview("第二卷", 0, 0, 0, true),
            ChapterPreview("末章", 0, 1, 6)
        )
        screen.setContent {
            DengyeTheme(false, AccentLamp.MAPLE) {
                BookDetailScreen(local, false, false, chaptersPreview = chapters,
                    onBack = {}, onToggleIntro = {}, onToggleShelf = {}, onSyncWeRead = {}, onOpenScraper = {},
                    onStartRead = { read = it })
            }
        }
        val list = screen.onNodeWithTag("book-detail-content")
        fun toggle(title: String, expand: Boolean) {
            val label = (if (expand) "展开：" else "收起：") + title
            list.performScrollToNode(hasContentDescription(label))
            screen.onNodeWithContentDescription(label).performClick()
        }
        list.performScrollToNode(hasText("第一卷"))
        list.performScrollToNode(hasText("第二卷"))
        // Top-level collapsed rows occupy one continuous paper group, not an icon-card per chapter.
        val firstBounds = screen.onNodeWithTag("detail-toc-row-0").getUnclippedBoundsInRoot()
        val secondBounds = screen.onNodeWithTag("detail-toc-row-6").getUnclippedBoundsInRoot()
        val firstHeight = firstBounds.bottom.value - firstBounds.top.value
        val secondHeight = secondBounds.bottom.value - secondBounds.top.value
        org.junit.Assert.assertTrue("compact accessible first row: $firstHeight", firstHeight in 43f..48f)
        org.junit.Assert.assertTrue("compact accessible second row: $secondHeight", secondHeight in 43f..48f)
        org.junit.Assert.assertTrue("continuous grouped rows", kotlin.math.abs(secondBounds.top.value - firstBounds.bottom.value) <= 1f)
        screen.onNodeWithText("第一部").assertDoesNotExist()
        screen.onNodeWithText("甲章").assertDoesNotExist()
        screen.onNodeWithText("末章").assertDoesNotExist()
        toggle("第一卷", true)
        list.performScrollToNode(hasText("第一部"))
        screen.onNodeWithText("甲章").assertDoesNotExist()
        toggle("第一部", true)
        list.performScrollToNode(hasText("甲章"))
        screen.onNodeWithText("甲章").assertIsDisplayed()
        screen.onNodeWithText("丙章").assertDoesNotExist()
        toggle("第一卷", false)
        screen.onNodeWithText("第一部").assertDoesNotExist()
        screen.onNodeWithText("甲章").assertDoesNotExist()
        toggle("第二卷", true)
        list.performScrollToNode(hasText("末章"))
        screen.onNodeWithText("末章").assertIsDisplayed()
        toggle("第一卷", true)
        list.performScrollToNode(hasText("甲章"))
        screen.onNodeWithText("甲章").assertIsDisplayed().performClick()
        screen.runOnIdle { assertEquals(3, read) }
    }

    @Test fun completedBookRestartsFromFirstChapterAndPreparingDisablesRepeatOpen() {
        var target: Int? = null
        var opens = 0
        var preparing by mutableStateOf(false)
        screen.setContent {
            DengyeTheme(false, AccentLamp.MAPLE) {
                BookDetailScreen(shared.copy(progress = 100f, currentChapter = 12), false, false,
                    onBack = {}, onToggleIntro = {}, onToggleShelf = {}, onSyncWeRead = {}, onOpenScraper = {},
                    onStartRead = { opens++; target = it; preparing = true }, isPreparingBook = preparing)
            }
        }
        screen.onNodeWithText("重读此书").performClick()
        screen.runOnIdle { assertEquals(0, target) }
        screen.onNodeWithText("正在准备正文…").assertIsNotEnabled().performTouchInput { click() }
        screen.runOnIdle { assertEquals(1, opens) }
    }

    @Test fun remoteBookMissingBodyDisplaysDownloadGuidanceInsteadOfFalseChapter() {
        var read = false
        screen.setContent {
            DengyeTheme(false, AccentLamp.MAPLE) {
                BookDetailScreen(shared, false, false,
                    chaptersPreview = emptyList(),
                    onBack = {}, onToggleIntro = {}, onToggleShelf = {}, onSyncWeRead = {}, onOpenScraper = {},
                    onStartRead = { read = true })
            }
        }
        screen.onNodeWithTag("book-detail-content").performScrollToNode(hasText("尚未下载正文"))
        screen.onNodeWithText("暂无本地正文").assertDoesNotExist()
        screen.onNodeWithText("开始阅读").assertIsDisplayed().performClick()
        screen.runOnIdle { assertEquals(true, read) }
    }

    @Test fun privateDetailKeepsReadActionVisibleAndGatesOnlineLookupBehindExplicitConsent() {
        var read = "none"
        var lookup = 0
        screen.setContent {
            DengyeTheme(false, AccentLamp.MAPLE) {
                BookDetailScreen(local, false, false,
                    chaptersPreview = listOf(ChapterPreview("上篇", 0, 0, 0, true), ChapterPreview("第一章", 0, 1, 0)),
                    onBack = {}, onToggleIntro = {}, onToggleShelf = {},
                    onSyncWeRead = {}, onOpenScraper = { lookup++ }, onStartRead = { read = it?.toString() ?: "resume" })
            }
        }
        screen.onNodeWithText("共读").assertDoesNotExist()
        val detail = screen.onNodeWithTag("book-detail-content")
        detail.performScrollToNode(hasText("上篇"))
        screen.onNodeWithText("第一章").assertDoesNotExist()
        screen.onNodeWithContentDescription("展开：上篇").performClick()
        detail.performScrollToNode(hasText("第一章"))
        screen.onNodeWithText("第一章").performClick()
        screen.runOnIdle { assertEquals("0", read) }
        screen.onNodeWithText("开始阅读").assertIsDisplayed().performClick()
        screen.runOnIdle { assertEquals("resume", read) }
        screen.onNodeWithContentDescription("更多书目操作").performClick()
        screen.onNodeWithText("在线查找书目信息…").performClick()
        screen.runOnIdle { assertEquals(0, lookup) }
        screen.onNodeWithText("取消").performClick()
        screen.runOnIdle { assertEquals(0, lookup) }
        screen.onNodeWithText("已在书架").performClick()
        screen.onNodeWithText("从书架移除？").assertExists()
        screen.onNodeWithText("取消").performClick()
        screen.onNodeWithText("开始阅读").assertIsDisplayed()
    }
}
