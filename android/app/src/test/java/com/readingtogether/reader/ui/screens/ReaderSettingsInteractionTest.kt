package com.readingtogether.reader.ui.screens

import android.content.Intent
import android.graphics.Bitmap
import androidx.test.platform.app.InstrumentationRegistry
import ui.feice.mochi.theme.MochiGraphics
import ui.feice.mochi.theme.MochiGraphicsLevel
import java.io.File
import android.os.BatteryManager
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import com.readingtogether.reader.data.AppThemeMode
import com.readingtogether.reader.reader.engine.FooterSlot
import com.readingtogether.reader.reader.engine.HeaderSlot
import com.readingtogether.reader.reader.engine.PaperTheme
import com.readingtogether.reader.reader.engine.ReaderTypographyConfig
import com.readingtogether.reader.ui.theme.AccentLamp
import com.readingtogether.reader.ui.theme.DengyeTheme
import dev.chrisbanes.haze.HazeState
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.annotation.LooperMode
import java.util.concurrent.atomic.AtomicInteger

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w360dp-h792dp-port-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
class ReaderSettingsInteractionTest {
    @get:Rule val ui = createComposeRule()

    /** Opt-in real native UI review. Production/default tests retain High. */
    private fun reviewFrame(name: String) {
        val output = System.getenv("VRESO_RENDER_DIR")?.takeIf { it.isNotBlank() } ?: return
        val priorLevel = MochiGraphics.level
        val priorMode = System.getProperty("robolectric.pixelCopyRenderMode")
        try {
            ui.runOnIdle { MochiGraphics.level = MochiGraphicsLevel.Mid }
            System.setProperty("robolectric.pixelCopyRenderMode", "software")
            ui.waitForIdle()
            val bitmap = requireNotNull(InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot())
            assertTrue(bitmap.width >= 360 && bitmap.height >= 760)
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

    @Test fun selectAndRemoveImportedFont() {
        val file = File("src/main/assets/fonts/SourceHanSerifCN-Regular.otf").absolutePath
        var config by mutableStateOf(ReaderTypographyConfig(importedFonts = mapOf("a" to "甲字体", file to "乙字体")))
        ui.setContent {
            DengyeTheme(false, AccentLamp.MAPLE) {
                ReaderAppearancePanel(config, null, HazeState(), { config = it }, {}, {}, {}, {}, {})
            }
        }
        ui.onNodeWithText("甲字体").performScrollTo().performClick()
        ui.onNodeWithText("标题字体").performScrollTo().performClick()
        ui.onNodeWithText("思源宋体").performScrollTo().performClick()
        ui.runOnIdle { assertEquals("source_han_serif", config.titleFont.key) }
        reviewFrame("title-bundled-fonts")
        ui.onNodeWithText("乙字体").performScrollTo().performClick()
        reviewFrame("title-imported-fonts")
        ui.runOnIdle {
            assertEquals("a", config.customFontPath)
            assertEquals(file, config.titleFontPath)
        }
        ui.onNodeWithText("管理").performScrollTo().performClick()
        ui.onAllNodesWithText("删除")[0].performScrollTo().performClick()
        ui.onNodeWithText("确认删除").performClick()
        ui.runOnIdle {
            assertEquals(mapOf(file to "乙字体"), config.importedFonts)
            assertEquals(ReaderTypographyConfig().font, config.font)
            assertEquals(file, config.titleFontPath)
            val reset = config.removeImportedFont(file)
            assertEquals(ReaderTypographyConfig().titleFont, reset.titleFont)
            assertNull(reset.titleFontPath)
        }
    }

    @Test fun fontSizeStepButtonsCommitNewSizeImmediately() {
        var config by mutableStateOf(ReaderTypographyConfig(fontSizeSp = 18f))
        ui.setContent {
            DengyeTheme(false, AccentLamp.MAPLE) {
                ReaderAppearancePanel(config.copy(appAppearanceDark = false), null, HazeState(),
                    onChange = { config = it.copy(appAppearanceDark = null) },
                    onPickCustomBackground = {}, onClearCustomBackground = {}, onPickCustomFont = {},
                    onSwitchToLayout = {}, onDone = {})
            }
        }
        ui.onNodeWithContentDescription("增大字号").performScrollTo().performClick()
        ui.waitForIdle()
        assertEquals(18.5f, config.fontSizeSp, .0001f)
        ui.onNodeWithContentDescription("缩小字号").performScrollTo().performClick()
        ui.waitForIdle()
        assertEquals(18f, config.fontSizeSp, .0001f)
    }

    @Test fun realLetterSpacingSliderCommitsOnlyAtReleaseAndSupportsAccessibility() {
        var config by mutableStateOf(ReaderTypographyConfig())
        val writes = AtomicInteger()
        ui.setContent {
            DengyeTheme(false, AccentLamp.MAPLE) {
                ReaderLayoutPanel(config, HazeState(), onChange = { config = it; writes.incrementAndGet() },
                    onSwitchToAppearance = {}, onDone = {})
            }
        }
        val slider = ui.onNodeWithContentDescription("字距")
        slider.performScrollTo().assertIsDisplayed()
        slider.performSemanticsAction(SemanticsActions.SetProgress) { it(.12f) }
        ui.waitForIdle()
        assertEquals(1, writes.get())
        assertEquals(.12f, config.letterSpacingEm, .0001f)
        ui.onNodeWithText("12%").assertIsDisplayed()

        // Inject a real drag in stages. Before ACTION_UP, only the UI draft
        // changes; no new renderer/VM config and no preference commit.
        slider.performTouchInput {
            down(center)
            moveTo(center + Offset(width * .14f, 0f))
            moveTo(center + Offset(width * .29f, 0f))
        }
        assertEquals(1, writes.get())
        assertEquals(.12f, config.letterSpacingEm, .0001f)
        slider.performTouchInput { up() }
        ui.waitForIdle()
        assertEquals(2, writes.get())
        assertTrue(config.letterSpacingEm > .12f)
        assertTrue(config.letterSpacingEm <= .24f)
    }

    private fun assertCompactSheet() {
        val root = ui.onRoot().fetchSemanticsNode().boundsInRoot
        val sheet = ui.onNode(SemanticsMatcher.expectValue(SemanticsProperties.PaneTitle, "阅读设置"),
            useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        val proportion = sheet.height / root.height
        assertTrue("Reader settings occupies ${proportion * 100f}% of available window", proportion in 0.43f..0.54f)
    }

    @Test fun headerFooterChoicesAreInlineCompactAndCollapseAfterActualSelection() {
        var config by mutableStateOf(ReaderTypographyConfig())
        ui.setContent {
            DengyeTheme(false, AccentLamp.MAPLE) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
                    ReaderLayoutPanel(config, HazeState(), onChange = { config = it },
                        onSwitchToAppearance = {}, onDone = {})
                }
            }
        }
        assertCompactSheet()
        reviewFrame("27-reader-layout-compact")
        ui.onNodeWithContentDescription("页眉位置").performScrollTo()
            .performSemanticsAction(SemanticsActions.SetProgress) { it(-8f) }
        ui.onNodeWithContentDescription("页脚位置").performScrollTo()
            .performSemanticsAction(SemanticsActions.SetProgress) { it(4f) }
        ui.runOnIdle {
            assertEquals(-8, config.headerOffsetDp)
            assertEquals(4, config.footerOffsetDp)
        }
        reviewFrame("37-reader-offsets")
        val header = ui.onNodeWithContentDescription("页眉左")
        header.performScrollTo().assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "章名")).performClick()
        ui.onNodeWithContentDescription("页眉左：章名").performScrollTo().assertIsSelected()
        val battery = ui.onNodeWithContentDescription("页眉左：电量")
        battery.performScrollTo().assertIsDisplayed()
        reviewFrame("28-reader-header-inline-battery-options")
        battery.performClick()
        assertEquals(HeaderSlot.BATTERY, config.headerLeft)
        header.assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "电量"))
        battery.assertDoesNotExist()
        val footer = ui.onNodeWithContentDescription("页脚右")
        footer.performScrollTo().performClick()
        ui.onNodeWithContentDescription("页脚右：时间").performScrollTo().assertIsSelected()
        val chapter = ui.onNodeWithContentDescription("页脚右：章名")
        chapter.performScrollTo().assertIsDisplayed()
        reviewFrame("29-reader-footer-inline-meta-options")
        chapter.performClick()
        assertEquals(FooterSlot.CHAPTER, config.footerRight)
        footer.assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "章名"))
        chapter.assertDoesNotExist()
        assertCompactSheet()
    }

    @Test fun appearanceSelectionChangesTheAppModeAndAvailablePaperWithoutAnIndependentNightToggle() {
        var mode by mutableStateOf(AppThemeMode.SYSTEM)
        var deviceDark by mutableStateOf(false)
        var base by mutableStateOf(ReaderTypographyConfig().withPaperPreference(PaperTheme.SAGE).withPaperPreference(PaperTheme.STARLIGHT))
        var modeWrites = 0
        ui.setContent {
            val dark = mode.resolve(deviceDark)
            DengyeTheme(dark, AccentLamp.MAPLE) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
                    ReaderAppearancePanel(base.copy(appAppearanceDark = dark), null, HazeState(),
                        onChange = { base = it.copy(appAppearanceDark = null) }, onPickCustomBackground = {},
                        onClearCustomBackground = {}, onPickCustomFont = {}, onSwitchToLayout = {}, onDone = {},
                        appThemeMode = mode, onSelectAppThemeMode = { mode = it; modeWrites++ })
                }
            }
        }
        assertCompactSheet()
        ui.onNodeWithText("跟随系统").assertIsDisplayed()
        ui.onNodeWithText("当前：冷雾").assertIsDisplayed()
        reviewFrame("30-reader-appearance-compact")
        ui.runOnIdle { deviceDark = true }
        ui.onNodeWithText("当前：暗蓝").assertIsDisplayed()
        assertEquals(0, modeWrites)
        ui.onNodeWithText("浅色").performClick()
        ui.onNodeWithText("当前：冷雾").assertIsDisplayed()
        assertEquals(AppThemeMode.LIGHT, mode)
        ui.onNodeWithContentDescription("夜间阅读").assertDoesNotExist()
        assertEquals(1, modeWrites)
    }

    @Test fun batteryStatusUsesPlatformScaleAndLiveStickyBroadcastWithoutInventingUnknownValues() {
        fun reading(level: Int, scale: Int) = Intent(Intent.ACTION_BATTERY_CHANGED)
            .putExtra(BatteryManager.EXTRA_LEVEL, level).putExtra(BatteryManager.EXTRA_SCALE, scale)
        assertEquals(75, batteryPercentFromIntent(reading(3, 4)))
        assertEquals(0, batteryPercentFromIntent(reading(0, 100)))
        assertEquals(100, batteryPercentFromIntent(reading(50, 50)))
        assertNull(batteryPercentFromIntent(reading(-1, 100)))
        assertNull(batteryPercentFromIntent(reading(1, 0)))
        assertNull(batteryPercentFromIntent(reading(101, 100)))
        assertNull(batteryPercentFromIntent(Intent("other")))

        // Robolectric simulates system delivery; production never sends this protected action.
        val context = RuntimeEnvironment.getApplication()
        @Suppress("DEPRECATION")
        context.sendStickyBroadcast(reading(3, 4))
        var enabled by mutableStateOf(true)
        ui.setContent {
            val percent by rememberReaderBatteryPercent(enabled)
            Box(Modifier.fillMaxSize()) { Text(percent?.let { "$it%" } ?: "—") }
        }
        ui.onNodeWithText("75%").assertIsDisplayed()
        ui.runOnIdle { context.sendBroadcast(reading(42, 100)) }
        ui.onNodeWithText("42%").assertIsDisplayed()
        ui.runOnIdle { enabled = false }
        ui.onNodeWithText("—").assertIsDisplayed()
        ui.runOnIdle { context.sendBroadcast(reading(11, 100)) }
        ui.onNodeWithText("—").assertIsDisplayed()
        ui.onNodeWithText("11%").assertDoesNotExist()
    }
}
