package com.readingtogether.reader.ui.components

import kotlin.math.abs
import org.junit.Assert.*
import org.junit.Test

class LiquidNavigationTest {
    @Test fun travelingLensStretchesThenReturnsToOriginalShape() {
        val rest = lensBounds(300f, 56f, 3, 0f, false, true)
        val mid = lensBounds(300f, 56f, 3, 0.5f, false, true)
        val end = lensBounds(300f, 56f, 3, 2f, false, true)
        assertTrue(mid.width > rest.width * 1.3)
        assertTrue(mid.height < rest.height * 0.83)
        assertEquals(rest.width, end.width, 0.001f)
        assertEquals(250f, end.center.x, 0.001f)
    }
    @Test fun continuousCoordinatesStayWithinTrayAndMirrorInRtl() {
        for (i in -10..115) {
            val p = i / 50f
            val ltr = lensBounds(284f, 60f, 3, p, false, true)
            val rtl = lensBounds(284f, 60f, 3, p, true, true)
            assertTrue(ltr.left >= -.001f && ltr.right <= 284.001f && ltr.top >= 0 && ltr.bottom <= 60)
            assertEquals(284f, rtl.center.x + ltr.center.x, 0.001f)
        }
    }
    @Test fun reducedMotionAndZeroSizedHostAreSafe() {
        val a = lensBounds(240f, 60f, 3, 0f, false, false)
        val b = lensBounds(240f, 60f, 3, 1.5f, false, false)
        assertTrue(abs(a.width - b.width) < 0.001f && abs(a.height - b.height) < 0.001f)
        assertTrue(lensBounds(0f, 60f, 3, 1f, false, true).isEmpty)
    }

    @Test fun liveFingerAndPendingReleaseTakePrecedenceOverLatePager() {
        assertEquals(1.4f, resolveLiquidPosition(1.4f, 2, 1.8f, .2f), .001f)
        assertEquals(1.8f, resolveLiquidPosition(Float.NaN, 2, 1.8f, .2f), .001f)
        assertEquals(2f, resolveLiquidPosition(Float.NaN, 2, 2f, .2f), .001f)
        assertEquals(.2f, resolveLiquidPosition(Float.NaN, -1, 2f, .2f), .001f)
    }

    @Test fun normalizedPaperRasterIsBoundedAndStableThroughImeResize() {
        val portrait = paperRasterSize(1080, 2376)
        assertEquals(portrait, paperRasterSize(1080, 1700))
        assertEquals(portrait, paperRasterSize(360, 792))
        val landscape = paperRasterSize(2376, 1080)
        assertEquals(portrait.width, landscape.height)
        assertEquals(portrait.height, landscape.width)
        assertTrue(portrait.width * portrait.height * 4 <= 4 * 1024 * 1024)
    }

}
