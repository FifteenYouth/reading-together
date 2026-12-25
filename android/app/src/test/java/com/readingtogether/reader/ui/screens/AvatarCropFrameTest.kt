package com.readingtogether.reader.ui.screens

import org.junit.Assert.assertEquals
import org.junit.Test

class AvatarCropFrameTest {
    @Test fun sourceCannotSlideOutOfTheCircleForPortraitAndLandscapeOrZoomBeyondFive() {
        val landscape = AvatarCropFrame.fit(400, 600, 1000, 300, 1f, Float.MAX_VALUE, -1000f)
        assertEquals(336f, landscape.diameter, .001f)
        assertEquals(0f, landscape.dy, .001f)
        assertEquals((1000 * landscape.scale - landscape.diameter) / 2, landscape.dx, .001f)
        val extreme = AvatarCropFrame.fit(400, 600, 300, 1000, 100f, 9999f, -9999f)
        assertEquals(5f * extreme.diameter / 300, extreme.scale, .001f)
        assertEquals((300 * extreme.scale - extreme.diameter) / 2, extreme.dx, .001f)
        assertEquals(-(1000 * extreme.scale - extreme.diameter) / 2, extreme.dy, .001f)
    }
}
