package com.readingtogether.reader.ui.screens

import android.graphics.Bitmap
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import com.readingtogether.reader.data.AppThemeMode
import com.readingtogether.reader.data.BookItem
import com.readingtogether.reader.data.BookReadingTime
import com.readingtogether.reader.data.ProfileReadingStats
import com.readingtogether.reader.data.ReaderUiState
import com.readingtogether.reader.data.ReadingHistory
import com.readingtogether.reader.data.ReadingHistoryBook
import com.readingtogether.reader.data.ReadingHistoryDay
import com.readingtogether.reader.ui.theme.AccentLamp
import com.readingtogether.reader.ui.theme.DengyeTheme
import org.junit.Assert.*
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
import java.time.LocalDate
import kotlin.math.abs

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w360dp-h792dp-port-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
class ReadingHistoryInteractionTest {
    @get:Rule val ui = createComposeRule()

    // Optional native review of actual UI surfaces, no substitute mock page.
    // Robolectric PixelCopy uses the supported matte rendering path only for
    // capturing review screenshots; default interaction tests retain High.
    private fun reviewFrame(name: String) {
        val output = System.getenv("VRESO_RENDER_DIR")?.takeIf { it.isNotBlank() } ?: return
        val priorLevel = MochiGraphics.level
        val priorMode = System.getProperty("robolectric.pixelCopyRenderMode")
        try {
            ui.runOnIdle { MochiGraphics.level = MochiGraphicsLevel.Mid }
            System.setProperty("robolectric.pixelCopyRenderMode", "software")
            ui.waitForIdle()
            val bitmap = requireNotNull(InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot())
            File(File(output).apply { mkdirs() }, "$name.png").outputStream().use {
                assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it))
            }
            bitmap.recycle()
        } finally {
            ui.runOnIdle { MochiGraphics.level = priorLevel }
            if (priorMode == null) System.clearProperty("robolectric.pixelCopyRenderMode")
            else System.setProperty("robolectric.pixelCopyRenderMode", priorMode)
            ui.waitForIdle()
        }
    }

    private val known = BookItem(
        id = "known-book", title = "灯下札记", author = "测试作者", publisher = "", words = "",
        category = "文学", kicker = "", bgTop = Color.Gray, bgBottom = Color.Gray,
        spineBg = Color.Gray, aura = Color.White, inShelf = true, progress = 0f,
        lastRead = "", intro = "", isPrivateImport = true
    )

    private fun fixtureHistory(): ReadingHistory {
        val start = LocalDate.of(2026, 12, 19)
        return ReadingHistory(days = (0L..6L).map { offset ->
            val date = start.plusDays(offset)
            val day = ReadingHistoryDay(dateKey = date.toString(), label = "${date.monthValue}.${date.dayOfMonth}")
            when (date.dayOfMonth) {
                25 -> day.copy(readerSeconds = 487L,
                    books = listOf(ReadingHistoryBook(bookId = known.id, title = "原书名", author = "测试作者",
                        readerSeconds = 487L)))
                23 -> day.copy(readerSeconds = 1200L, unattributedReaderSeconds = 1200L)
                24 -> day.copy(readerSeconds = 900L, wereadSeconds = 360L,
                    unattributedReaderSeconds = 120L, unattributedWeReadSeconds = 60L,
                    books = listOf(
                        ReadingHistoryBook(bookId = known.id, title = "原书名", author = "测试作者",
                            readerSeconds = 600L, wereadSeconds = 300L),
                        ReadingHistoryBook(bookId = "unknown-old-id", title = null, readerSeconds = 180L)
                    ))
                else -> day
            }
        })
    }

    @Test fun cumulativeReadingOpensStandaloneHistoryAndShowsVerifiedDailyBreakdowns() {
        var dark by mutableStateOf(false)
        var historyOpen by mutableStateOf(false)
        var signature by mutableStateOf("Stay in middle")
        val history = fixtureHistory()
        ui.setContent {
            val state = ReaderUiState(themeMode = if (dark) AppThemeMode.DARK else AppThemeMode.LIGHT,
                serverBaseUrl = "https://fixture.invalid", authToken = "test-only", isAdmin = true,
                currentUsername = "paper_lamp", currentDisplayName = "书房主人",
                currentMotto = signature,
                books = listOf(known),
                profileDeviceHistory = ProfileReadingStats(localSeconds = 12600L, streakDays = 3,
                    totalAnnotations = 7, totalNotes = 2, heatmapLevels = List(84) { if (it % 5 == 0) 2 else 0 }),
                profileDeviceBookTimes = mapOf(known.id to BookReadingTime(6000L, 1800L)))
            DengyeTheme(dark, AccentLamp.MAPLE) {
                if (historyOpen) ReadingHistoryScreen(history, listOf(known), loading = false,
                    errorMessage = null, onBack = { historyOpen = false }, onRetry = {})
                else ProfileScreen(state = state, onOpenAuth = {}, onOpenSettings = {}, onPickAvatar = {},
                    onSyncCloud = {}, onSyncWeRead = {}, onOpenWeReadConfig = {},
                    onOpenReadingHistory = { historyOpen = true })
            }
        }
        val name = ui.onNodeWithText("书房主人", useUnmergedTree = true).getUnclippedBoundsInRoot()
        val badge = ui.onNodeWithText("管理员", useUnmergedTree = true).getUnclippedBoundsInRoot()
        val handle = ui.onNodeWithText("@paper_lamp", useUnmergedTree = true).getUnclippedBoundsInRoot()
        assertTrue("Administrator badge shares the display-name line", abs((name.top.value + name.bottom.value - badge.top.value - badge.bottom.value) / 2f) < 4f)
        assertTrue("Badge sits after the display name", badge.left >= name.right)
        assertTrue("The account handle is a distinct line", handle.top.value >= name.bottom.value - 1f)
        ui.onNodeWithText("Stay in middle", useUnmergedTree = true).assertIsDisplayed()
        ui.onNodeWithText("已计入", substring = true).assertDoesNotExist()
        ui.onNodeWithText("历史活动：", substring = true).assertDoesNotExist()
        ui.onNodeWithTag("profile-reading-history").assertIsDisplayed()
        reviewFrame("31-profile-refined-light")
        ui.runOnIdle { dark = true }
        reviewFrame("32-profile-refined-dark")
        ui.runOnIdle { dark = false; signature = "在纸页之间，保存一点安静。" }
        ui.onNodeWithText("在纸页之间，保存一点安静。", useUnmergedTree = true).assertIsDisplayed()
        reviewFrame("31b-profile-kai-signature")
        ui.runOnIdle { signature = "Stay in middle" }
        ui.onNodeWithTag("profile-reading-history").performClick()
        ui.onNodeWithText("阅读记录").assertIsDisplayed()
        ui.onNodeWithText("最近七日").assertIsDisplayed()

        // The top two genuine dates are both visible without tapping a
        // chart bar. The same edition can have different actual daily durations.
        val scroll = ui.onNodeWithTag("reading-history-scroll")
        ui.onNodeWithTag("history-day-2026-12-25").assertIsSelected()
        ui.onNodeWithTag("history-day-total-2026-12-25").assertIsDisplayed().assertTextEquals("8 分钟 7 秒")
        ui.onNodeWithTag("history-day-total-2026-12-24").assertIsDisplayed().assertTextEquals("21 分钟")
        val todayBook = ui.onNodeWithTag("history-book-2026-12-25-known-book")
        val yesterdayBook = ui.onNodeWithTag("history-book-2026-12-24-known-book")
        todayBook.assertIsDisplayed()
        yesterdayBook.assertIsDisplayed()
        ui.onNode(hasText("8 分钟 7 秒") and hasAnyAncestor(hasTestTag("history-book-2026-12-25-known-book")),
            useUnmergedTree = true).assertIsDisplayed()
        ui.onNode(hasText("15 分钟") and hasAnyAncestor(hasTestTag("history-book-2026-12-24-known-book")),
            useUnmergedTree = true).assertIsDisplayed()
        ui.onNodeWithText("灯页 10 分钟 · 微信读书 5 分钟").assertIsDisplayed()
        reviewFrame("33-reading-history-light")
        ui.runOnIdle { dark = true }
        reviewFrame("34-reading-history-dark")

        // A chart jump positions the corresponding section, without replacing
        // the list. A legacy day keeps its actual unattributed activity.
        ui.onNodeWithTag("history-day-2026-12-23").performClick()
        ui.onNodeWithTag("history-day-total-2026-12-23").assertIsDisplayed().assertTextEquals("20 分钟")
        ui.onNode(hasText("未分书时长") and hasAnyAncestor(hasTestTag("history-section-2026-12-23")),
            useUnmergedTree = true).assertIsDisplayed()
        ui.onNodeWithTag("history-book-2026-12-23-known-book").assertDoesNotExist()

        // Scroll through every date, including earlier verified zero days.
        // They are actual independent list sections, not filtered by selection.
        for ((index, day) in history.days.asReversed().withIndex()) {
            scroll.performScrollToIndex(index + 1)
            ui.onNodeWithTag("history-section-${day.dateKey}").assertIsDisplayed()
            if (day.readerSeconds == 0L && day.wereadSeconds == 0L) {
                ui.onNodeWithTag("history-day-total-${day.dateKey}").assertTextEquals("0 秒")
                ui.onNode(hasText("无阅读记录") and hasAnyAncestor(hasTestTag("history-section-${day.dateKey}")),
                    useUnmergedTree = true).assertExists()
            }
        }
        scroll.performScrollToIndex(2)
        ui.onNodeWithTag("history-book-2026-12-24-unknown-old-id").assertExists()
        ui.onNodeWithText("书名未保存").assertExists()
        ui.onNodeWithText("unknown-old-id").assertDoesNotExist()
        ui.onNodeWithTag("history-day-total-2026-12-24").assertTextEquals("21 分钟")
        scroll.performScrollToIndex(0)
        ui.onNodeWithTag("history-day-total-2026-12-25").assertTextEquals("8 分钟 7 秒")
        ui.onNodeWithContentDescription("返回").performClick()
        ui.onNodeWithTag("profile-reading-history").assertIsDisplayed()
        ui.onNodeWithText("阅读记录").assertDoesNotExist()
    }

    @Test fun loadingAndFailureDoNotInventSevenZeroDays() {
        var loading by mutableStateOf(true)
        var error by mutableStateOf<String?>(null)
        var retries = 0
        ui.setContent {
            DengyeTheme(false, AccentLamp.MAPLE) {
                ReadingHistoryScreen(ReadingHistory(), emptyList(), loading, error, {}, { retries++ })
            }
        }
        ui.onNodeWithText("正在读取阅读记录…").assertIsDisplayed()
        ui.onNodeWithText("最近七日").assertDoesNotExist()
        ui.onNodeWithTag("history-day-total-2026-12-25").assertDoesNotExist()
        ui.runOnIdle { loading = false; error = "fixture error" }
        ui.onNodeWithText("暂时无法读取阅读记录").assertIsDisplayed()
        ui.onNodeWithText("重试").performClick()
        assertEquals(1, retries)
        ui.onNodeWithText("0 秒").assertDoesNotExist()
    }
}
