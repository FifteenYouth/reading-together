package com.readingtogether.reader.ui.screens

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import com.readingtogether.reader.data.BookItem
import com.readingtogether.reader.data.BookReadingStatSummary
import com.readingtogether.reader.data.BookReview
import com.readingtogether.reader.data.BookReviewPage
import com.readingtogether.reader.data.ReviewKind
import com.readingtogether.reader.ui.theme.AccentLamp
import com.readingtogether.reader.ui.theme.DengyeTheme
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.annotation.LooperMode
import ui.feice.mochi.theme.MochiGraphics
import ui.feice.mochi.theme.MochiGraphicsLevel
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w360dp-h792dp-port-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
class BookReviewInteractionTest {
    @get:Rule val ui = createAndroidComposeRule<ComponentActivity>()
    private lateinit var oldGraphics: MochiGraphicsLevel
    private var oldCopyMode: String? = null

    @Before fun prepareScreenshot() {
        oldGraphics = MochiGraphics.level
        oldCopyMode = System.getProperty("robolectric.pixelCopyRenderMode")
        if (!System.getenv("VRESO_RENDER_DIR").isNullOrBlank()) {
            MochiGraphics.level = MochiGraphicsLevel.Mid
            System.setProperty("robolectric.pixelCopyRenderMode", "software")
        }
    }

    @After fun restoreScreenshot() {
        MochiGraphics.level = oldGraphics
        oldCopyMode?.let { System.setProperty("robolectric.pixelCopyRenderMode", it) }
            ?: System.clearProperty("robolectric.pixelCopyRenderMode")
    }

    private fun review(book: BookItem, id: String, kind: ReviewKind, mine: Boolean,
                       title: String = "", body: String = "灯光照在旧信上，一页纸也可以收藏一段漫长的时光。") =
        BookReview(id, book.id, kind, title, body, if (mine) "self" else "mate",
            if (mine) "林舟" else "方岚", if (mine) "林" else "方", isMine = mine,
            createdAt = 1_798_000_000_000L, updatedAt = 1_798_000_000_000L, isLocal = book.isPrivateImport)

    private fun screenshot(name: String) {
        val output = System.getenv("VRESO_RENDER_DIR")?.takeIf(String::isNotBlank) ?: return
        ui.waitForIdle()
        val bitmap = requireNotNull(InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot())
        val colors = HashSet<Int>()
        for (y in 0 until bitmap.height step 8) for (x in 0 until bitmap.width step 8) colors += bitmap.getPixel(x, y)
        assertTrue(bitmap.width >= 360 && bitmap.height >= 760 && colors.size > 12)
        File(File(output).apply { mkdirs() }, "$name.png").outputStream().use {
            assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it))
        }
        bitmap.recycle()
    }

    private fun openReviews() {
        ui.onNodeWithTag("book-detail-content").performScrollToNode(hasText("书评"))
        ui.onNodeWithText("书评").assertIsDisplayed().performClick()
    }

    private fun scrollReviewRow(matcher: SemanticsMatcher) =
        ui.onNodeWithTag("book-detail-content").performScrollToNode(matcher)

    @Test fun realDurationAndBothReviewKindsAreDiscoverableAndForeignReviewsAreReadOnly() {
        val book = editorialBooks(ui.activity).first()
        val short = review(book, "short", ReviewKind.SHORT, true)
        val long = review(book, "long", ReviewKind.LONG, false, "时间写在纸上",
            "作品并不依赖复杂情节，而是用旧信、远山与灯光写出记忆的重量。\n\n" +
                "语言克制，细部纤毫毕现。在一次又一次的重读里，人物的孤独终于显出余温。")
        val all = listOf(short, long)
        var filter by mutableStateOf<ReviewKind?>(null)
        var account by mutableStateOf("owner-a")
        var statsReady by mutableStateOf(false)
        var selectedByUi: ReviewKind? = null
        ui.setContent {
            DengyeTheme(false, AccentLamp.MAPLE) {
                BookDetailScreen(book, false, false,
                    bookStatSummary = BookReadingStatSummary(bookLocalSeconds = 2700, bookWeReadSeconds = 1800),
                    bookStatsReady = statsReady, bookStatsSourceLabel = "本机及云端记录",
                    reviewPage = BookReviewPage(all.filter { filter == null || it.kind == filter }
                        .map { if (account == "owner-a") it else it.copy(isMine = false) }, 1, 1),
                    reviewScopeIdentity = account, reviewKind = filter, reviewsCanWrite = true,
                    onSelectReviewKind = { selectedByUi = it; filter = it },
                    onBack = {}, onToggleIntro = {}, onToggleShelf = {}, onSyncWeRead = {}, onOpenScraper = {}, onStartRead = {})
            }
        }
        scrollReviewRow(hasTestTag("detail-reading-duration"))
        ui.onNodeWithTag("detail-reading-duration").assertTextEquals("暂未取得")
        ui.runOnIdle { statsReady = true }
        ui.onNodeWithTag("detail-reading-duration").assertTextEquals("45分").assertIsDisplayed()
        ui.onNodeWithTag("detail-weread-duration").assertTextEquals("30分").assertIsDisplayed()
        ui.onNodeWithText("阅读记录").performClick()
        scrollReviewRow(hasText("从微信读书导入记录…"))
        ui.onNodeWithText("本书阅读时长").assertDoesNotExist()
        screenshot("18-detail-with-reading-time")
        openReviews()
        scrollReviewRow(hasTestTag("review-preview-long"))
        ui.onNodeWithTag("review-preview-long").assertIsDisplayed()
        screenshot("19-detail-reviews")
        scrollReviewRow(hasText("长评 1"))
        ui.onNodeWithText("长评 1").performClick()
        ui.runOnIdle { assertEquals(ReviewKind.LONG, selectedByUi) }
        ui.onNodeWithTag("review-preview-short").assertDoesNotExist()
        scrollReviewRow(hasTestTag("review-preview-long"))
        ui.onNodeWithTag("review-preview-long").performClick()
        ui.onNodeWithTag("review-full-body").assertTextEquals(long.content).assertIsDisplayed()
        ui.onNodeWithTag("review-preview-long").assertDoesNotExist()
        ui.onNodeWithText("编辑书评").assertDoesNotExist()
        ui.onNodeWithText("删除书评").assertDoesNotExist()
        screenshot("20-long-review")
        ui.onNodeWithText("关闭").performClick()
        scrollReviewRow(hasText("全部 2"))
        ui.onNodeWithText("全部 2").performClick()
        scrollReviewRow(hasTestTag("review-preview-short"))
        ui.onNodeWithTag("review-preview-short").performClick()
        ui.onNodeWithText("编辑书评").assertExists()
        ui.runOnIdle { account = "owner-b" }
        ui.onNodeWithTag("review-full-body").assertDoesNotExist()
        scrollReviewRow(hasTestTag("review-preview-short"))
        ui.onNodeWithTag("review-preview-short").performClick()
        ui.onNodeWithText("编辑书评").assertDoesNotExist()
        ui.onNodeWithText("删除书评").assertDoesNotExist()
    }

    @Test fun privateShortReviewSaveFailureKeepsDraftAndDeleteRequiresOwnerConfirmation() {
        val book = editorialBooks(ui.activity).first().copy(isPrivateImport = true, isRemoteBook = false)
        var list by mutableStateOf(emptyList<BookReview>())
        var saves = 0
        var deletes = 0
        var payload: Triple<ReviewKind, String, String>? = null
        var deleteTarget: String? = null
        ui.setContent {
            DengyeTheme(true, AccentLamp.MAPLE) {
                BookDetailScreen(book, false, false, reviewPage = BookReviewPage(list, list.size, 0),
                    reviewsCanWrite = true,
                    onSaveReview = { id, kind, title, body ->
                        assertNull(id)
                        saves++
                        payload = Triple(kind, title, body)
                        if (saves == 1) Result.failure(IllegalStateException("本机暂时无法写入"))
                        else { list = listOf(review(book, "mine", kind, true, title, body)); Result.success(Unit) }
                    },
                    onDeleteReview = { id ->
                        deletes++; deleteTarget = id
                        if (deletes == 1) Result.failure(IllegalStateException("本机暂时无法删除"))
                        else { list = emptyList(); Result.success(Unit) }
                    },
                    onBack = {}, onToggleIntro = {}, onToggleShelf = {}, onSyncWeRead = {}, onOpenScraper = {}, onStartRead = {})
            }
        }
        openReviews()
        scrollReviewRow(hasText("写短评"))
        ui.onNodeWithText("写短评").performClick()
        ui.onNodeWithText("仅保存到这台设备，不会上传至云端书房。").assertExists()
        ui.onNodeWithText("保存短评").performScrollTo().assertIsNotEnabled()
        ui.onNodeWithContentDescription("书评正文").performTextInput("我想留下这一刻的阅读感受。")
        screenshot("22-private-short-review-editor")
        ui.onNodeWithText("保存短评").performScrollTo().performClick()
        ui.onNodeWithText("本机暂时无法写入").assertExists()
        ui.onNodeWithContentDescription("书评正文").assertTextContains("我想留下这一刻的阅读感受。")
        ui.onNodeWithText("保存短评").performScrollTo().performClick()
        ui.runOnIdle { assertEquals(2, saves); assertEquals(Triple(ReviewKind.SHORT, "", "我想留下这一刻的阅读感受。"), payload) }
        scrollReviewRow(hasTestTag("review-preview-mine"))
        ui.onNodeWithTag("review-preview-mine").performClick()
        ui.onNodeWithText("删除书评").performScrollTo().performClick()
        ui.runOnIdle { assertEquals(0, deletes) }
        ui.onNodeWithText("取消").performClick()
        ui.onNodeWithText("删除书评").performScrollTo().performClick()
        ui.onNodeWithText("确认删除").performClick()
        ui.onNodeWithText("本机暂时无法删除").assertExists()
        ui.onNodeWithText("确认删除").performClick()
        ui.runOnIdle { assertEquals(2, deletes); assertEquals("mine", deleteTarget) }
        ui.onNodeWithTag("review-preview-mine").assertDoesNotExist()
    }

    @Test fun longReviewValidatesTitleAndUnicodeLimitsBeforeCallingSave() {
        val book = editorialBooks(ui.activity).first()
        var saved: Triple<ReviewKind, String, String>? = null
        var opened by mutableStateOf(true)
        ui.setContent {
            DengyeTheme(false, AccentLamp.MAPLE) {
                if (opened) BookReviewEditorSheet(book, ReviewKind.LONG, null, null, { opened = false },
                    onSave = { id, kind, title, body ->
                        assertNull(id); saved = Triple(kind, title, body); Result.success(Unit)
                    })
            }
        }
        ui.onNodeWithText("发表后，云端书房中的其他书友可以看到这篇书评。").assertExists()
        ui.onNodeWithContentDescription("书评正文").performTextInput("完整书评")
        ui.onNodeWithText("发表长评").performScrollTo().assertIsNotEnabled()
        ui.onNodeWithContentDescription("书评标题").performTextReplacement("字".repeat(121))
        ui.onNodeWithText("发表长评").performScrollTo().assertIsNotEnabled()
        ui.onNodeWithContentDescription("书评标题").performTextReplacement("灯下阅读")
        ui.onNodeWithContentDescription("书评正文").performTextReplacement(
            "最打动我的不是情节，而是那些沉默的时刻。作者借旧信与窗外灯光，在日常生活中寻找记忆的重量。\n\n" +
                "读到最后，才发现人物一直在学习如何与时间相处。合上书时，余韵仍像一盏没有熄灭的灯。")
        screenshot("21-long-review-editor")
        val unicodeBody = "📘".repeat(500)
        ui.onNodeWithContentDescription("书评正文").performTextReplacement(unicodeBody)
        ui.onNodeWithText("500 / 12000").assertExists()
        ui.onNodeWithText("发表长评").performScrollTo().assertIsEnabled().performClick()
        ui.runOnIdle { assertEquals(Triple(ReviewKind.LONG, "灯下阅读", unicodeBody), saved); assertFalse(opened) }
    }

    @Test fun unsupportedServerIsNotAnEmptyReviewListOrFakeWriteCapability() {
        val book = editorialBooks(ui.activity).first()
        var retry = 0
        ui.setContent {
            DengyeTheme(false, AccentLamp.MAPLE) {
                BookDetailScreen(book, false, false, reviewsUnsupported = true, reviewsCanWrite = true,
                    reviewError = "升级服务器", onRefreshReviews = { retry++ },
                    onBack = {}, onToggleIntro = {}, onToggleShelf = {}, onSyncWeRead = {}, onOpenScraper = {}, onStartRead = {})
            }
        }
        openReviews()
        scrollReviewRow(hasText("当前服务器尚未支持书评"))
        ui.onNodeWithText("当前服务器尚未支持书评").assertExists()
        ui.onNodeWithText("写短评").assertDoesNotExist()
        ui.onNodeWithText("还没有书评").assertDoesNotExist()
        scrollReviewRow(hasText("重新检测"))
        // The list scrolls behind floating navigation. Bring the actual retry
        // control above the overlapping persistent reading-action island.
        ui.onNodeWithTag("book-detail-content").performTouchInput {
            swipeUp(startY = height * .75f, endY = height * .42f, durationMillis = 350)
        }
        ui.onNodeWithText("重新检测").assertIsDisplayed().performClick()
        ui.runOnIdle { assertEquals(1, retry) }
    }
}
