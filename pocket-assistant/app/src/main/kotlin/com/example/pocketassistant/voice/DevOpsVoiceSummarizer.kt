package com.example.pocketassistant.voice

object DevOpsVoiceSummarizer {

    fun summarizeOutcome(
        prompt: String,
        rawOutput: String,
        finalResult: String? = null,
        language: String = "en"
    ): String {
        val isHebrew = (language.lowercase() == "he" || language.lowercase() == "iw")
        val lowerPrompt = prompt.lowercase()
        val lowerOutput = rawOutput.lowercase()
        val combined = "$lowerPrompt $lowerOutput"

        // 1. Unit Test Results
        val isTestRelated = combined.contains("test") || combined.contains("tests") || combined.contains("בדיקות") || combined.contains("טסטים")
        if (isTestRelated) {
            val isSuccess = rawOutput.contains("BUILD SUCCESSFUL") || rawOutput.contains("OK\n") || rawOutput.contains("Ran ")
            val isFailed = rawOutput.contains("BUILD FAILED") || rawOutput.contains("FAILURE") || rawOutput.contains("FAILED")

            if (isSuccess && !isFailed) {
                val timeMatch = Regex("in (\\d+[ms]+(?: \\d+s)?)").find(rawOutput)
                val duration = timeMatch?.groupValues?.get(1) ?: ""
                return if (isHebrew) {
                    if (duration.isNotBlank()) "כל בדיקות היחידה עברו בהצלחה תוך $duration." else "כל בדיקות היחידה עברו בהצלחה."
                } else {
                    if (duration.isNotBlank()) "All unit tests passed successfully in $duration." else "All unit tests passed successfully."
                }
            } else if (isFailed) {
                return if (isHebrew) {
                    "הרצת הבדיקות נכשלה. פרטי השגיאות מוצגים בצ'אט."
                } else {
                    "The unit test run failed. Review the failed tests in the terminal."
                }
            }
        }

        // 2. APK Build Results
        val isBuildRelated = combined.contains("assembledebug") || combined.contains("build") || combined.contains("apk") || combined.contains("compile") || combined.contains("תבנה") || combined.contains("בנה")
        if (isBuildRelated) {
            val isSuccess = rawOutput.contains("BUILD SUCCESSFUL")
            val isFailed = rawOutput.contains("BUILD FAILED")

            if (isSuccess && !isFailed) {
                return if (isHebrew) {
                    "בניית קובץ ה-APK הסתיימה בהצלחה."
                } else {
                    "Debug APK built successfully."
                }
            } else if (isFailed) {
                return if (isHebrew) {
                    "בניית ה-APK נכשלה עם שגיאות קומפילציה."
                } else {
                    "The APK build failed with compilation errors."
                }
            }
        }

        // 3. Git Status Results
        if (combined.contains("git status") || combined.contains("git diff") || combined.contains("סטטוס גיט")) {
            if (rawOutput.contains("working tree clean") || rawOutput.contains("nothing to commit")) {
                return if (isHebrew) {
                    "מאגר הגיט נקי, אין שינויים שלא נשמרו."
                } else {
                    "Working tree is clean. No uncommitted changes."
                }
            } else if (rawOutput.contains("Changes to be committed") || rawOutput.contains("Untracked files") || rawOutput.contains("modified:")) {
                return if (isHebrew) {
                    "נמצאו שינויים שטרם נשמרו במאגר הגיט."
                } else {
                    "Git reports pending modifications in the workspace."
                }
            }
        }

        // 4. General fallback: extract clean concise sentence from result or output
        val source = (finalResult?.takeIf { it.isNotBlank() } ?: rawOutput).trim()
        val cleaned = cleanTextForTts(source)
        val firstSentence = extractFirstSentence(cleaned)

        return if (firstSentence.isNotBlank()) {
            firstSentence.take(160)
        } else {
            if (isHebrew) "המשימה הושלמה בהצלחה." else "Task completed successfully."
        }
    }

    private fun cleanTextForTts(text: String): String {
        return text
            .replace(Regex("```[\\s\\S]*?```"), "") // remove code blocks
            .replace(Regex("`[^`]+`"), "") // remove inline backticks
            .replace(Regex("#+\\s*"), "") // remove markdown headers
            .replace(Regex("\\[([^\\]]+)\\]\\([^\\)]+\\)"), "$1") // replace markdown links with text
            .replace(Regex("[*_-]{2,}"), " ") // remove bold/italic/dividers
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    private fun extractFirstSentence(text: String): String {
        val sentences = text.split(Regex("(?<=[.!?])\\s+"))
        for (s in sentences) {
            val trimmed = s.trim()
            if (trimmed.length in 15..160 && !trimmed.startsWith("http") && !trimmed.contains("/")) {
                return trimmed
            }
        }
        return sentences.firstOrNull()?.trim() ?: text
    }
}
