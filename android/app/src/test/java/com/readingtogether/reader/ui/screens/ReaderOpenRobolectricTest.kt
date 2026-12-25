package com.readingtogether.reader.ui.screens

import android.graphics.Bitmap
import android.content.Intent
import android.os.BatteryManager
import androidx.test.platform.app.InstrumentationRegistry
import ui.feice.mochi.theme.MochiGraphics
import ui.feice.mochi.theme.MochiGraphicsLevel
import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Before
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithContentDescription
import kotlinx.coroutines.Dispatchers
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.annotation.LooperMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w360dp-h792dp-port-xhdpi")
@LooperMode(LooperMode.Mode.PAUSED)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ReaderOpenRobolectricTest : ReaderOpenCases() {
    @Before fun setReviewBatteryFixture() {
        if (!System.getenv("VRESO_RENDER_DIR").isNullOrBlank()) {
            // Synthetic review device only: deliver a real sticky battery
            // broadcast through the production receiver, never fake UI text.
            @Suppress("DEPRECATION")
            RuntimeEnvironment.getApplication().sendStickyBroadcast(Intent(Intent.ACTION_BATTERY_CHANGED)
                .putExtra(BatteryManager.EXTRA_LEVEL, 74).putExtra(BatteryManager.EXTRA_SCALE, 100))
        }
    }

    // Real multi-page content, sized for instrumented font/glyph code running without a
    // device's optimized native scheduling. Device regression retains the larger chapter.
    override val paragraphCount = 22
    // API35 exception diagnostics showed the same native Paint.measureText workload
    // taking >30 seconds through Robolectric's background instrumentation; on-main
    // execution is deterministic. Actual devices still use the production dispatcher.
    override val renderDispatcher = Dispatchers.Main.immediate
    // The native bitmap renderer is also asserted pixel-for-pixel in ReaderNativeRenderTest.
    // Robolectric has no reliable window PixelCopy service; check the real canvas node here.
    override fun assertReaderFrame() {
        ui.onNodeWithContentDescription("阅读正文").assertIsDisplayed()
    }

    // A review-only capture of the real opened EPUB, never an imitation reader.
    // The normal test and actual device keep the production High graphics path.
    override fun reviewFrame(name: String) {
        val dir = System.getenv("VRESO_RENDER_DIR")?.takeIf { it.isNotBlank() } ?: return
        val original = MochiGraphics.level
        val priorMode = System.getProperty("robolectric.pixelCopyRenderMode")
        try {
            ui.runOnIdle { MochiGraphics.level = MochiGraphicsLevel.Mid }
            System.setProperty("robolectric.pixelCopyRenderMode", "software")
            ui.waitForIdle()
            val bitmap = requireNotNull(InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot())
            File(File(dir).apply { mkdirs() }, "$name.png").outputStream().use {
                assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it))
            }
            bitmap.recycle()
        } finally {
            ui.runOnIdle { MochiGraphics.level = original }
            if (priorMode == null) System.clearProperty("robolectric.pixelCopyRenderMode")
            else System.setProperty("robolectric.pixelCopyRenderMode", priorMode)
            ui.waitForIdle()
        }
    }
}
