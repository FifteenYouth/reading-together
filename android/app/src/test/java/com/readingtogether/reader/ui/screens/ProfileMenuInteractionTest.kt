package com.readingtogether.reader.ui.screens

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.runtime.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.*
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import com.readingtogether.reader.data.AppThemeMode
import com.readingtogether.reader.data.ReaderUiState
import com.readingtogether.reader.ui.theme.AccentLamp
import com.readingtogether.reader.ui.theme.DengyeTheme
import java.io.File
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.annotation.LooperMode
import ui.feice.mochi.effect.glass.MochiBackdrop
import ui.feice.mochi.effect.glass.rememberMochiBackdrop
import ui.feice.mochi.theme.MochiGraphics
import ui.feice.mochi.theme.MochiGraphicsLevel

/** The real Profile header dropdown; the screenshot path uses Mochi's supported matte fallback. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w360dp-h792dp-port-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
class ProfileMenuInteractionTest {
    @get:Rule val ui = createAndroidComposeRule<ComponentActivity>()

    @Test fun appearanceMenuSamplesIndependentBodyAndSelectsOrDismisses() {
        val renderDir = System.getenv("VRESO_RENDER_DIR")?.takeIf { it.isNotBlank() }
        val originalGraphics = MochiGraphics.level
        val originalCapture = System.getProperty("robolectric.pixelCopyRenderMode")
        try {
            if (renderDir != null) {
                // Software screenshots cannot exercise the Android GPU lens; the app
                // remains on the production High level on devices.
                MochiGraphics.level = MochiGraphicsLevel.Mid
                System.setProperty("robolectric.pixelCopyRenderMode", "software")
            }
            var selected by mutableStateOf(AppThemeMode.SYSTEM)
            var capture by mutableStateOf(true)
            var calls = 0
            var menuVisible = false
            var page: MochiBackdrop? = null
            var sampled: MochiBackdrop? = null
            var observed = 0
            ui.setContent {
                val state = ReaderUiState(themeMode = selected)
                DengyeTheme(state.isDark, AccentLamp.MAPLE) {
                    val source = rememberMochiBackdrop(Color.White)
                    SideEffect { page = source }
                    CompositionLocalProvider(LocalCollectionControlBackdropProbe provides { label, backdrop ->
                        if (label == "外观模式") {
                            observed++
                            sampled = backdrop
                        }
                    }) {
                        ProfileScreen(state, {}, {}, {}, {}, {}, {},
                            onSelectThemeMode = { calls++; selected = it },
                            sharedBackdrop = source, captureBackdrop = capture,
                            onTransientMenuVisibility = { menuVisible = it })
                    }
                }
            }
            ui.runOnIdle {
                assertTrue("Observe the actual header control", observed > 0)
                assertNotNull("The scrolling page is an independent source", page)
                assertSame("The header is outside the captured scrolling body", page, sampled)
                assertFalse(menuVisible)
            }

            fun openMenu() {
                ui.onNodeWithContentDescription("外观模式").performClick()
                listOf("跟随系统", "浅色", "深色").forEach { ui.onNodeWithText(it).assertIsDisplayed() }
                ui.runOnIdle { assertTrue(menuVisible) }
            }
            openMenu()
            val menu = ui.onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.PaneTitle) and
                hasAnyDescendant(hasText("深色")), useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
            val row = ui.onNodeWithText("深色").fetchSemanticsNode().boundsInRoot
            val density = ui.activity.resources.displayMetrics.density
            val menuWidth = menu.width / density
            val rowHeight = row.height / density
            println("Profile appearance menu actual width: $menuWidth dp; item height $rowHeight dp")
            assertTrue("The real menu is compact: $menuWidth dp", menuWidth in 158f..209f)
            assertTrue("Each choice is touch-sized: $rowHeight dp", rowHeight in 40f..54f)
            if (renderDir != null) {
                val bitmap = requireNotNull(InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot())
                try {
                    assertTrue(bitmap.width >= 360 && bitmap.height >= 760)
                    val file = File(File(renderDir).apply { mkdirs() }, "09-profile-dropdown.png")
                    file.outputStream().use { assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) }
                } finally {
                    bitmap.recycle()
                }
            }

            // Dismissing outside neither mutates the selected mode nor loses the menu anchor.
            ui.onNode(isRoot() and hasAnyDescendant(hasText("深色"))).performTouchInput {
                click(Offset(width * .1f, height * .92f))
            }
            ui.onNodeWithText("深色").assertDoesNotExist()
            ui.runOnIdle { assertFalse(menuVisible); assertEquals(0, calls) }
            openMenu()
            ui.onNodeWithText("深色").performClick()
            ui.onNodeWithText("深色").assertDoesNotExist()
            ui.runOnIdle {
                assertEquals(AppThemeMode.DARK, selected)
                assertEquals(1, calls)
                assertFalse(menuVisible)
            }
            openMenu()
            // Hiding the page tears down its capture & closes any open menu.
            ui.runOnIdle { capture = false }
            ui.onNodeWithText("深色").assertDoesNotExist()
            ui.runOnIdle { assertNull(sampled); assertFalse(menuVisible); assertEquals(1, calls) }
        } finally {
            MochiGraphics.level = originalGraphics
            originalCapture?.let { System.setProperty("robolectric.pixelCopyRenderMode", it) }
                ?: System.clearProperty("robolectric.pixelCopyRenderMode")
        }
    }
}
