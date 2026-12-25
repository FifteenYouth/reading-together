package com.readingtogether.reader.ui.screens

import android.animation.ValueAnimator
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.readingtogether.reader.MainActivity
import com.readingtogether.reader.data.ReaderCrashReceipt
import com.readingtogether.reader.data.readingDateKey
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Exercise the real cold-launch folio → populated browse surface boundary on a
 * native Android window. CI normally disables system animations for reader smoke;
 * this test deliberately enables and drives the natural brand timeline, with the
 * production graphics level, and restores the original device setting afterward.
 */
@RunWith(AndroidJUnit4::class)
class MainActivityLaunchDeviceTest {
    @get:Rule val ui = createEmptyComposeRule()

    @Test fun coldLaunchWithMotionRevealsLiveShelfAndNavigatesWithoutCrash() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        fun shell(command: String): String =
            ParcelFileDescriptor.AutoCloseInputStream(instrumentation.uiAutomation.executeShellCommand(command))
                .bufferedReader().use { it.readText().trim() }
        val originalScale = shell("settings get global animator_duration_scale")
        var scenario: ActivityScenario<MainActivity>? = null
        try {
            shell("settings put global animator_duration_scale 1")
            // Wait for the OS to propagate its animation-scale setting to this
            // process before the real Activity evaluates shouldPlayBrandLaunch().
            var motion = false
            val deadline = SystemClock.uptimeMillis() + 5000
            do {
                instrumentation.runOnMainSync { motion = ValueAnimator.areAnimatorsEnabled() }
                if (!motion) SystemClock.sleep(100)
            } while (!motion && SystemClock.uptimeMillis() < deadline)
            assertTrue("Cold-launch regression must actually animate", motion)
            assertNull("A prior instrumentation crash must not silently skip the brand timeline",
                ReaderCrashReceipt.read(context))

            ui.mainClock.autoAdvance = false
            scenario = ActivityScenario.launch(MainActivity::class.java)
            ui.mainClock.advanceTimeByFrame()
            ui.waitUntil(10_000) {
                ui.onAllNodesWithTag("vreso-brand-launch").fetchSemanticsNodes(atLeastOneRootRequired = false).isNotEmpty()
            }
            ui.onNodeWithTag("vreso-brand-launch").assertExists()
            // A genuine intermediate frame must still be present, not an instantly
            // completed or disabled animation. Draw through the reveal, including
            // the frame where native page capture begins.
            repeat(20) { ui.mainClock.advanceTimeByFrame(); ui.waitForIdle() }
            ui.onNodeWithTag("vreso-brand-launch").assertIsDisplayed()
            repeat(80) { ui.mainClock.advanceTimeByFrame(); ui.waitForIdle() }
            ui.onNodeWithTag("vreso-brand-launch").assertDoesNotExist()
            ui.mainClock.autoAdvance = true
            ui.waitForIdle()

            fun tab(name: String) = ui.onNode(hasText(name) and
                SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab))
            tab("书架").assertIsSelected().assertIsDisplayed()
            ui.onNodeWithContentDescription("导入本地书籍，仅保存在此设备").assertIsDisplayed()
            // A transient Mochi popup may own a second full-window Compose
            // root. Identify the real main screen by its unique live action.
            fun mainScreenFrame(action: String) =
                ui.onNode(isRoot() and hasAnyDescendant(hasContentDescription(action))).captureToImage()
            assertTrue("Real shelf renders after the transition",
                mainScreenFrame("导入本地书籍，仅保存在此设备").width > 100)

            // Leave the app untouched across the post-opening idle window, including
            // any asynchronous first-page capture/initialization.
            SystemClock.sleep(2200)
            ui.waitForIdle()
            assertEquals(Lifecycle.State.RESUMED, requireNotNull(scenario).state)
            assertNull(ReaderCrashReceipt.read(context))

            // Open a genuine Mochi liquid popup on the real High hardware
            // render graph. It must remain out of the recorded shelf subtree.
            ui.onNodeWithContentDescription("排序与书架显示").assertIsDisplayed().performClick()
            ui.onNodeWithText("按默认排序").assertIsDisplayed()
            assertTrue("Native dropdown renders without recursive page capture",
                ui.onNode(isRoot() and hasAnyDescendant(hasText("按默认排序"))).captureToImage().height > 100)
            ui.onNodeWithText("按默认排序").performClick()
            ui.waitUntil(5_000) { ui.onAllNodesWithText("按默认排序").fetchSemanticsNodes().isEmpty() }
            assertNull(ReaderCrashReceipt.read(context))

            tab("书库").performClick()
            tab("书库").assertIsSelected()
            ui.onNodeWithContentDescription("搜索公共书名、作者或译者").assertIsDisplayed()
            ui.onNodeWithText("按默认排序").assertDoesNotExist()
            assertTrue("The actual library frame renders after closing the shelf popup",
                mainScreenFrame("搜索公共书名、作者或译者").height > 100)
            assertNull("No renderer crash after menu closure and navigation", ReaderCrashReceipt.read(context))
            tab("我的").performClick()
            tab("我的").assertIsSelected()
            ui.onNodeWithContentDescription("外观模式").assertIsDisplayed().performClick()
            ui.onNodeWithText("跟随系统").assertIsDisplayed()
            assertTrue("Profile liquid popup also renders on the independent body source",
                ui.onNode(isRoot() and hasAnyDescendant(hasText("跟随系统"))).captureToImage().width > 100)
            ui.onNodeWithText("跟随系统").performClick()
            ui.waitUntil(5_000) { ui.onAllNodesWithText("跟随系统").fetchSemanticsNodes().isEmpty() }
            assertNull(ReaderCrashReceipt.read(context))
            ui.onNodeWithTag("profile-reading-history").assertIsDisplayed().performClick()
            ui.onNodeWithText("阅读记录").assertIsDisplayed()
            ui.waitUntil(15_000) { ui.onAllNodesWithText("最近七日").fetchSemanticsNodes().isNotEmpty() }
            ui.onNodeWithText("最近七日").assertIsDisplayed()
            val today = java.time.LocalDate.parse(readingDateKey())
            val days = (0L..6L).map { today.minusDays(it).toString() }
            // The same continuously scrolling page must contain every date,
            // not just whichever bar was selected.
            for (date in days) {
                ui.onNodeWithTag("reading-history-scroll").performScrollToNode(hasTestTag("history-section-$date"))
                ui.onNodeWithTag("history-day-total-$date").assertExists()
            }
            ui.onNodeWithTag("reading-history-scroll").performScrollToIndex(0)
            ui.waitUntil(5_000) {
                ui.onAllNodes(hasText("我的") and
                    SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab)).fetchSemanticsNodes().isEmpty()
            }
            assertTrue("Independent reading-history screen actually renders",
                ui.onNode(isRoot() and hasAnyDescendant(hasText("最近七日"))).captureToImage().height > 100)
            // Test Android's real back dispatcher, not just closing a mock screen.
            requireNotNull(scenario).onActivity { it.onBackPressedDispatcher.onBackPressed() }
            tab("我的").assertIsSelected().assertIsDisplayed()
            ui.onNodeWithTag("profile-reading-history").assertIsDisplayed()
            assertNull("No native render crash while returning from history", ReaderCrashReceipt.read(context))
            ui.onNodeWithContentDescription("设置").assertIsDisplayed().performClick()
            ui.onNodeWithText("阅读外观").assertIsDisplayed()
            ui.onNodeWithContentDescription("返回").assertIsDisplayed().performClick()
            tab("我的").assertIsSelected()
            tab("书架").performClick()
            tab("书架").assertIsSelected()
            ui.onNodeWithContentDescription("导入本地书籍，仅保存在此设备").assertIsDisplayed()
            assertEquals(Lifecycle.State.RESUMED, requireNotNull(scenario).state)
            assertNull("No new local crash receipt after live navigation", ReaderCrashReceipt.read(context))
        } finally {
            ui.mainClock.autoAdvance = true
            scenario?.close()
            if (originalScale.matches(Regex("[0-9]+(?:\\.[0-9]+)?"))) {
                shell("settings put global animator_duration_scale $originalScale")
            } else shell("settings delete global animator_duration_scale")
        }
    }
}
