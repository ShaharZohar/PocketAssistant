package com.example.pocketassistant.voice

import org.junit.Assert.assertTrue
import org.junit.Test

class DevOpsVoiceSummarizerTest {

    @Test
    fun testSummarizeUnitTestSuccess() {
        val raw = "> Task :app:testDebugUnitTest\nBUILD SUCCESSFUL in 3s\n24 actionable tasks: 24 up-to-date"
        val summaryEn = DevOpsVoiceSummarizer.summarizeOutcome(
            prompt = "cd pocket-assistant && ./gradlew testDebugUnitTest --no-daemon",
            rawOutput = raw,
            language = "en"
        )
        assertTrue(summaryEn.contains("All unit tests passed successfully"))

        val summaryHe = DevOpsVoiceSummarizer.summarizeOutcome(
            prompt = "תריץ בדיקות",
            rawOutput = raw,
            language = "he"
        )
        assertTrue(summaryHe.contains("כל בדיקות היחידה עברו בהצלחה"))
    }

    @Test
    fun testSummarizeUnitTestFailure() {
        val raw = "Test failed: com.example.MyTest > testSomething FAILED\nBUILD FAILED in 2s"
        val summaryEn = DevOpsVoiceSummarizer.summarizeOutcome(
            prompt = "run unit tests",
            rawOutput = raw,
            language = "en"
        )
        assertTrue(summaryEn.contains("unit test run failed"))

        val summaryHe = DevOpsVoiceSummarizer.summarizeOutcome(
            prompt = "run unit tests",
            rawOutput = raw,
            language = "he"
        )
        assertTrue(summaryHe.contains("הרצת הבדיקות נכשלה"))
    }

    @Test
    fun testSummarizeBuildApkSuccess() {
        val raw = "> Task :app:assembleDebug\nBUILD SUCCESSFUL in 5s\n36 actionable tasks: 36 up-to-date"
        val summaryEn = DevOpsVoiceSummarizer.summarizeOutcome(
            prompt = "cd pocket-assistant && ./gradlew assembleDebug --no-daemon",
            rawOutput = raw,
            language = "en"
        )
        assertTrue(summaryEn.contains("Debug APK built successfully"))

        val summaryHe = DevOpsVoiceSummarizer.summarizeOutcome(
            prompt = "תבנה אפליקציה",
            rawOutput = raw,
            language = "he"
        )
        assertTrue(summaryHe.contains("בניית קובץ ה-APK הסתיימה בהצלחה"))
    }

    @Test
    fun testSummarizeGitStatusClean() {
        val raw = "On branch main\nYour branch is up to date with 'origin/main'.\nnothing to commit, working tree clean"
        val summaryEn = DevOpsVoiceSummarizer.summarizeOutcome(
            prompt = "git status",
            rawOutput = raw,
            language = "en"
        )
        assertTrue(summaryEn.contains("Working tree is clean"))

        val summaryHe = DevOpsVoiceSummarizer.summarizeOutcome(
            prompt = "סטטוס גיט",
            rawOutput = raw,
            language = "he"
        )
        assertTrue(summaryHe.contains("מאגר הגיט נקי"))
    }
}

