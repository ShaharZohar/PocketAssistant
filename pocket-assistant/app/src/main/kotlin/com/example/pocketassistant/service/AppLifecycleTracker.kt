package com.example.pocketassistant.service

/**
 * Tracks whether the main UI is actively visible in the foreground.
 * Used to suppress notifications when the user is actively using the app.
 */
object AppLifecycleTracker {
    @Volatile
    var isAppInForeground: Boolean = false
}
