package com.example.pocketassistant.service

import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppLifecycleTrackerTest {

    @After
    fun tearDown() {
        AppLifecycleTracker.isAppInForeground = false
    }

    @Test
    fun `isAppInForeground toggles state correctly`() {
        AppLifecycleTracker.isAppInForeground = false
        assertFalse(AppLifecycleTracker.isAppInForeground)

        AppLifecycleTracker.isAppInForeground = true
        assertTrue(AppLifecycleTracker.isAppInForeground)
    }
}
