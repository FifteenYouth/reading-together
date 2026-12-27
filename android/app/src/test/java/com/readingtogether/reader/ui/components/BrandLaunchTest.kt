package com.readingtogether.reader.ui.components

import org.junit.Assert.*
import org.junit.Test

class BrandLaunchTest {
    @Test fun motionRunsOnlyOnAnOrdinaryColdLaunchAndCanRespectReducedMotion() {
        assertTrue(shouldPlayBrandLaunch(false, false, false, true))
        assertFalse(shouldPlayBrandLaunch(false, false, false, true, enabled = false))
        assertFalse(shouldPlayBrandLaunch(true, false, false, true))
        assertFalse(shouldPlayBrandLaunch(false, true, false, true))
        assertFalse(shouldPlayBrandLaunch(false, false, true, true))
        assertFalse(shouldPlayBrandLaunch(false, false, false, false))
    }
}
