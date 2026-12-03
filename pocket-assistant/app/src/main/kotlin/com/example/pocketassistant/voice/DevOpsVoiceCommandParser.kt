package com.example.pocketassistant.voice

import java.util.Locale

enum class DevOpsAction {
    RUN_TESTS,
    BUILD_APK,
    GIT_STATUS,
    DEPLOY_APP,
    CLEAN_SCRATCH,
    CANCEL_TASK
}

data class DevOpsCommand(
    val action: DevOpsAction,
    val rawQuery: String,
    val executionPrompt: String,
    val spokenConfirmationEn: String,
    val spokenConfirmationHe: String
)

object DevOpsVoiceCommandParser {

    private val WAKE_PHRASES = listOf(
        "hey pocket assistant", "pocket assistant", "pocketassistant",
        "hey pocket", "pocket", "hey assistant", "assistant",
        "היי פוקט", "פוקט", "היי אסיסטנט", "אסיסטנט"
    )

    fun parse(spokenText: String): DevOpsCommand? {
        val trimmed = spokenText.trim()
        if (trimmed.isBlank()) return null

        // Strip wake phrase if present at the start
        var normalized = trimmed.lowercase(Locale.ROOT)
        for (wake in WAKE_PHRASES) {
            if (normalized.startsWith(wake)) {
                normalized = normalized.removePrefix(wake).trim()
                break
            }
        }

        // Clean punctuation
        normalized = normalized.replace(Regex("[.,?!:;]+"), "").trim()
        if (normalized.isBlank()) return null

        // 1. RUN TESTS
        if (matchesAny(normalized,
                "run tests", "run unit tests", "run test", "execute tests", "test app", "run the tests",
                "תריץ טסטים", "תריץ בדיקות", "בדיקות יחידה", "הרץ בדיקות", "הרץ טסטים", "בצע טסטים")) {
            return DevOpsCommand(
                action = DevOpsAction.RUN_TESTS,
                rawQuery = trimmed,
                executionPrompt = "cd pocket-assistant && ./gradlew testDebugUnitTest --no-daemon",
                spokenConfirmationEn = "Running the unit test suite now.",
                spokenConfirmationHe = "מריץ את בדיקות היחידה כעת."
            )
        }

        // 2. BUILD APK
        if (matchesAny(normalized,
                "build apk", "build the app", "build debug apk", "compile app", "assemble debug", "build project",
                "תבנה אפליקציה", "תבנה apk", "לבנות אפליקציה", "בנה אפליקציה", "קמפל", "בנה apk")) {
            return DevOpsCommand(
                action = DevOpsAction.BUILD_APK,
                rawQuery = trimmed,
                executionPrompt = "cd pocket-assistant && ./gradlew assembleDebug --no-daemon",
                spokenConfirmationEn = "Building the debug APK now.",
                spokenConfirmationHe = "בונה את קובץ ה-APK כעת."
            )
        }

        // 3. GIT STATUS & DIFF
        if (matchesAny(normalized,
                "git status", "check git", "what changed", "git diff", "repo status", "git check",
                "סטטוס גיט", "מה השתנה", "בדיקת גיט", "בדוק גיט", "מצב גיט", "שינויים בגיט")) {
            return DevOpsCommand(
                action = DevOpsAction.GIT_STATUS,
                rawQuery = trimmed,
                executionPrompt = "git status -s && git diff --stat",
                spokenConfirmationEn = "Checking repository status and changes.",
                spokenConfirmationHe = "בודק את מצב מאגר הגיט והשינויים."
            )
        }

        // 4. DEPLOY TO TABLET
        if (matchesAny(normalized,
                "deploy to tablet", "update app", "deploy app", "install on tablet", "deploy apk", "push to tablet",
                "תתקין בטאבלט", "עדכן אפליקציה", "עדכן את האפליקציה", "תפרוס בטאבלט", "התקן בטאבלט", "עדכון אפליקציה")) {
            return DevOpsCommand(
                action = DevOpsAction.DEPLOY_APP,
                rawQuery = trimmed,
                executionPrompt = "cd pocket-assistant && ./gradlew assembleDebug --no-daemon",
                spokenConfirmationEn = "Compiling and updating the app for your tablet.",
                spokenConfirmationHe = "בונה ומעדכן את האפליקציה בטאבלט."
            )
        }

        // 5. CLEAN SCRATCH
        if (matchesAny(normalized,
                "clean scratch", "clear scratch", "clean session", "clear chat", "wipe scratch",
                "נקה סשן", "נקה צאט", "נקה צ'אט", "מחק שיחה", "נקה שיחה", "אפס סשן")) {
            return DevOpsCommand(
                action = DevOpsAction.CLEAN_SCRATCH,
                rawQuery = trimmed,
                executionPrompt = "CLEAR_SESSION",
                spokenConfirmationEn = "Clearing session files and scratch environment.",
                spokenConfirmationHe = "מנקה את קבצי הסשן וסביבת העבודה."
            )
        }

        // 6. CANCEL TASK
        if (matchesAny(normalized,
                "cancel task", "stop task", "stop execution", "cancel", "stop",
                "עצור משימה", "בטל משימה", "עצור", "בטל", "תעצור")) {
            return DevOpsCommand(
                action = DevOpsAction.CANCEL_TASK,
                rawQuery = trimmed,
                executionPrompt = "CANCEL_CURRENT_TASK",
                spokenConfirmationEn = "Stopping active task execution.",
                spokenConfirmationHe = "עוצר את ביצוע המשימה."
            )
        }

        return null
    }

    private fun matchesAny(text: String, vararg phrases: String): Boolean {
        return phrases.any { phrase ->
            text == phrase || text.contains(phrase)
        }
    }
}

