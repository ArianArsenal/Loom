package com.example.loom

import com.example.loom.util.AppUpdater
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppUpdaterTest {
    @Test
    fun newerVersionsAreFound() {
        assertTrue(AppUpdater.isNewer("2.0.0", "1.2"))
        assertTrue(AppUpdater.isNewer("v2.0.1", "2.0.0"))
        assertTrue(AppUpdater.isNewer("2.1", "2.0.9"))
        assertFalse(AppUpdater.isNewer("2.0.0", "2.0.0"))
        assertFalse(AppUpdater.isNewer("1.2", "2.0.0"))
        assertFalse(AppUpdater.isNewer("2.0", "2.0.0"))
    }
}
