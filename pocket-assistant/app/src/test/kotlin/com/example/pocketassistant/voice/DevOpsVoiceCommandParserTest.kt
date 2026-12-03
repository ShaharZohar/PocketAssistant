package com.example.pocketassistant.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class DevOpsVoiceCommandParserTest {

    @Test
    fun testParseRunTestsEnglish() {
        val cmd1 = DevOpsVoiceCommandParser.parse("Hey Pocket, run unit tests")
        assertNotNull(cmd1)
        assertEquals(DevOpsAction.RUN_TESTS, cmd1?.action)
        assertEquals("cd pocket-assistant && ./gradlew testDebugUnitTest --no-daemon", cmd1?.executionPrompt)

        val cmd2 = DevOpsVoiceCommandParser.parse("run tests please")
        assertNotNull(cmd2)
        assertEquals(DevOpsAction.RUN_TESTS, cmd2?.action)
    }

    @Test
    fun testParseRunTestsHebrew() {
        val cmd1 = DevOpsVoiceCommandParser.parse("היי פוקט, תריץ בדיקות")
        assertNotNull(cmd1)
        assertEquals(DevOpsAction.RUN_TESTS, cmd1?.action)

        val cmd2 = DevOpsVoiceCommandParser.parse("תריץ טסטים")
        assertNotNull(cmd2)
        assertEquals(DevOpsAction.RUN_TESTS, cmd2?.action)
    }

    @Test
    fun testParseBuildApk() {
        val cmdEn = DevOpsVoiceCommandParser.parse("pocket build apk")
        assertNotNull(cmdEn)
        assertEquals(DevOpsAction.BUILD_APK, cmdEn?.action)
        assertEquals("cd pocket-assistant && ./gradlew assembleDebug --no-daemon", cmdEn?.executionPrompt)

        val cmdHe = DevOpsVoiceCommandParser.parse("תבנה אפליקציה")
        assertNotNull(cmdHe)
        assertEquals(DevOpsAction.BUILD_APK, cmdHe?.action)
    }

    @Test
    fun testParseGitStatus() {
        val cmdEn = DevOpsVoiceCommandParser.parse("check git status")
        assertNotNull(cmdEn)
        assertEquals(DevOpsAction.GIT_STATUS, cmdEn?.action)

        val cmdHe = DevOpsVoiceCommandParser.parse("סטטוס גיט")
        assertNotNull(cmdHe)
        assertEquals(DevOpsAction.GIT_STATUS, cmdHe?.action)
    }

    @Test
    fun testParseDeployApp() {
        val cmdEn = DevOpsVoiceCommandParser.parse("hey assistant update app")
        assertNotNull(cmdEn)
        assertEquals(DevOpsAction.DEPLOY_APP, cmdEn?.action)

        val cmdHe = DevOpsVoiceCommandParser.parse("תתקין בטאבלט")
        assertNotNull(cmdHe)
        assertEquals(DevOpsAction.DEPLOY_APP, cmdHe?.action)
    }

    @Test
    fun testParseCleanScratch() {
        val cmdEn = DevOpsVoiceCommandParser.parse("clean scratch")
        assertNotNull(cmdEn)
        assertEquals(DevOpsAction.CLEAN_SCRATCH, cmdEn?.action)

        val cmdHe = DevOpsVoiceCommandParser.parse("נקה סשן")
        assertNotNull(cmdHe)
        assertEquals(DevOpsAction.CLEAN_SCRATCH, cmdHe?.action)
    }

    @Test
    fun testParseCancelTask() {
        val cmdEn = DevOpsVoiceCommandParser.parse("stop task")
        assertNotNull(cmdEn)
        assertEquals(DevOpsAction.CANCEL_TASK, cmdEn?.action)

        val cmdHe = DevOpsVoiceCommandParser.parse("עצור משימה")
        assertNotNull(cmdHe)
        assertEquals(DevOpsAction.CANCEL_TASK, cmdHe?.action)
    }

    @Test
    fun testNonDevOpsPromptReturnsNull() {
        assertNull(DevOpsVoiceCommandParser.parse("What is the weather today?"))
        assertNull(DevOpsVoiceCommandParser.parse("How do I write a Kotlin function?"))
        assertNull(DevOpsVoiceCommandParser.parse("מה השעה עכשיו?"))
        assertNull(DevOpsVoiceCommandParser.parse(""))
    }
}

