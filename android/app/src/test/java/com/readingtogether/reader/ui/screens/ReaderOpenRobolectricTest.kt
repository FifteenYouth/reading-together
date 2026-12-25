package com.readingtogether.reader.ui.screens

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithContentDescription
import kotlinx.coroutines.Dispatchers
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.annotation.LooperMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w360dp-h792dp-port-xhdpi")
@LooperMode(LooperMode.Mode.PAUSED)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ReaderOpenRobolectricTest : ReaderOpenCases() {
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
}
