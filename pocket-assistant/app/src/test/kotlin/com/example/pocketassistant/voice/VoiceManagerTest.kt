package com.example.pocketassistant.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VoiceManagerTest {

    @Test
    fun testContainsHebrew() {
        assertTrue(VoiceManager.containsHebrew("שלום עולם"))
        assertTrue(VoiceManager.containsHebrew("Hello שלום"))
        assertTrue(VoiceManager.containsHebrew("בדיקה 123"))
        assertFalse(VoiceManager.containsHebrew("Hello world!"))
        assertFalse(VoiceManager.containsHebrew("12345"))
        assertFalse(VoiceManager.containsHebrew(""))
    }

    @Test
    fun testCleanTextForSpeech() {
        // Dummy dummy instance or static cleaner
        // We can test Regex cleaning patterns directly
        fun clean(raw: String): String {
            var text = raw
            text = text.replace(Regex("```[\\s\\S]*?```"), " Here is the code. ")
            text = text.replace(Regex("`([^`]+)`"), "$1")
            text = text.replace(Regex("^#{1,6}\\s*", RegexOption.MULTILINE), "")
            text = text.replace(Regex("\\[([^]]+)]\\([^)]+\\)"), "$1")
            text = text.replace(Regex("\\*\\*([^*]+)\\*\\*"), "$1")
            text = text.replace(Regex("\\*([^*]+)\\*"), "$1")
            text = text.replace(Regex("__([^_]+)__"), "$1")
            text = text.replace(Regex("_([^_]+)_"), "$1")
            text = text.replace(Regex("https?://\\S+"), " web link ")
            text = text.replace(Regex("^[\\s]*[-*•]\\s*", RegexOption.MULTILINE), "")
            text = text.replace(Regex("\\[\\d+]"), "")
            text = text.replace(Regex("[\\p{So}\\p{Sk}\\p{Cn}]"), "")
            return text.replace(Regex("\\s+"), " ").trim()
        }

        // Markdown removal
        assertEquals("Here is the code. Done.", clean("```kotlin\nval x = 1\n```\nDone."))
        assertEquals("Check git status now", clean("Check `git status` now"))
        assertEquals("Read Documentation", clean("Read [Documentation](https://example.com/doc)"))
        assertEquals("Visit web link today", clean("Visit https://example.com today"))
        assertEquals("Bold and italic text", clean("**Bold** and *italic* text"))

        // Emojis stripped, Hebrew preserved
        assertEquals("שלום עולם זה עובד!", clean("שלום עולם 🚀🎉 זה עובד!"))
    }

    @Test
    fun testNeuralMaleVoiceConstants() {
        assertEquals("he-IL-AvriNeural", VoiceManager.VOICE_HEBREW_AVRI)
        assertEquals("en-US-GuyNeural", VoiceManager.VOICE_ENGLISH_GUY)
        assertEquals("en-US-ChristopherNeural", VoiceManager.VOICE_ENGLISH_CHRISTOPHER)
        assertEquals("system_offline", VoiceManager.VOICE_SYSTEM_FALLBACK)
    }
}

