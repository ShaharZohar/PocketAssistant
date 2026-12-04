package com.example.pocketassistant.ui

import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test

class AssistantViewModelTest {

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    @Test
    fun testDetectEmotion_angryKeywords() {
        assertEquals(AvatarEmotion.ANGRY, AssistantViewModel.detectEmotion("An error occurred during build"))
        assertEquals(AvatarEmotion.ANGRY, AssistantViewModel.detectEmotion("This test failed completely"))
        assertEquals(AvatarEmotion.ANGRY, AssistantViewModel.detectEmotion("Found a dangerous bug"))
        assertEquals(AvatarEmotion.ANGRY, AssistantViewModel.detectEmotion("Unable to connect to server"))
    }

    @Test
    fun testDetectEmotion_happyKeywords() {
        assertEquals(AvatarEmotion.HAPPY, AssistantViewModel.detectEmotion("Haha that is so funny!"))
        assertEquals(AvatarEmotion.HAPPY, AssistantViewModel.detectEmotion("Awesome work, everything works great!"))
        assertEquals(AvatarEmotion.HAPPY, AssistantViewModel.detectEmotion("Perfect, wonderful result!"))
        assertEquals(AvatarEmotion.HAPPY, AssistantViewModel.detectEmotion("Cheers and have a smile!"))
    }

    @Test
    fun testDetectEmotion_curiousKeywordsAndQuestions() {
        assertEquals(AvatarEmotion.CURIOUS, AssistantViewModel.detectEmotion("Why did the build succeed?"))
        assertEquals(AvatarEmotion.CURIOUS, AssistantViewModel.detectEmotion("How does the relay server work?"))
        assertEquals(AvatarEmotion.CURIOUS, AssistantViewModel.detectEmotion("What if we change the port?"))
        assertEquals(AvatarEmotion.CURIOUS, AssistantViewModel.detectEmotion("Could this be a mystery?"))
        assertEquals(AvatarEmotion.CURIOUS, AssistantViewModel.detectEmotion("Is it ready?"))
    }

    @Test
    fun testDetectEmotion_neutralDefaults() {
        assertEquals(AvatarEmotion.NEUTRAL, AssistantViewModel.detectEmotion("Running git status."))
        assertEquals(AvatarEmotion.NEUTRAL, AssistantViewModel.detectEmotion("The file contains 20 lines."))
        assertEquals(AvatarEmotion.NEUTRAL, AssistantViewModel.detectEmotion("Initialized workspace."))
    }

    @Test
    fun testDisplayMessage_initializationAndDefaults() {
        val msg = DisplayMessage(
            sender = "Claude",
            content = "⚡ Executing command...",
            isTerminal = true,
            isExecuting = true,
            activeStep = "Running Bash",
            thinkingText = "Planning command..."
        )

        assertEquals("Claude", msg.sender)
        assertEquals("⚡ Executing command...", msg.content)
        assertTrue(msg.isTerminal)
        assertTrue(msg.isExecuting)
        assertEquals("Running Bash", msg.activeStep)
        assertEquals("Planning command...", msg.thinkingText)
    }

    @Test
    fun testDisplayMessage_serializationRoundtrip() {
        val original = DisplayMessage(
            sender = "Claude",
            content = "All tests passed.",
            isTerminal = true,
            modelName = "claude-code",
            isExecuting = false,
            activeStep = null,
            thinkingText = "Reasoning completed.",
            subagentSteps = listOf(
                SubagentStep("subagent", "Subagent (a2a97e8c)", "Subagent task in progress"),
                SubagentStep("skill", "Skill", "code-review")
            )
        )

        val serialized = json.encodeToString(DisplayMessage.serializer(), original)
        val decoded = json.decodeFromString<DisplayMessage>(serialized)

        assertEquals(original.sender, decoded.sender)
        assertEquals(original.content, decoded.content)
        assertEquals(original.isTerminal, decoded.isTerminal)
        assertEquals(original.modelName, decoded.modelName)
        assertEquals(original.isExecuting, decoded.isExecuting)
        assertNull(decoded.activeStep)
        assertEquals(original.thinkingText, decoded.thinkingText)
        assertEquals(2, decoded.subagentSteps.size)
        assertEquals("subagent", decoded.subagentSteps[0].type)
        assertEquals("Subagent (a2a97e8c)", decoded.subagentSteps[0].name)
        assertEquals("skill", decoded.subagentSteps[1].type)
    }

    @Test
    fun testParseStepsAndCleanContent_extractsMarkersAndLeavesCleanBottomLine() {
        val raw = """
            🛠️ [Bash] -> git status
            🤖 [Subagent (46dd710d)] Subagent working...
            🧩 [Skill] -> code-review
            
            The working tree is completely clean and all 15 tests pass.
        """.trimIndent()

        val (steps, cleanContent) = AssistantViewModel.parseStepsAndCleanContent(raw)

        assertEquals(3, steps.size)
        assertEquals("tool", steps[0].type)
        assertEquals("Bash", steps[0].name)
        assertEquals("subagent", steps[1].type)
        assertEquals("Subagent (46dd710d)", steps[1].name)
        assertEquals("skill", steps[2].type)
        assertEquals("Skill", steps[2].name)

        assertEquals("The working tree is completely clean and all 15 tests pass.", cleanContent)
    }

    @Test
    fun testParseStepsAndCleanContent_stripsClaudeSdkDiagnosticAndJsonLines() {
        val raw = """
            [claude-code:unrecognized_model] {"model":"gemma4:31b","query_source":"sdk"}
            {"type":"system","status":"init"}
            The docs folder contains 6 markdown files.
        """.trimIndent()

        val (_, cleanContent) = AssistantViewModel.parseStepsAndCleanContent(raw)
        assertEquals("The docs folder contains 6 markdown files.", cleanContent)
    }

    @Test
    fun testAssistantModeEnum() {
        val modes = AssistantMode.values()
        assertEquals(2, modes.size)
        assertTrue(modes.contains(AssistantMode.OLLAMA_CHAT))
        assertTrue(modes.contains(AssistantMode.CLAUDE_CODE))
    }

    @Test
    fun testClaudeControllerConfigDefaultsAndDisplayProperties() {
        val defaultConfig = com.example.pocketassistant.data.ClaudeControllerConfig()
        assertEquals("claude-3-7-sonnet-20250219", defaultConfig.model)
        assertEquals("3.7 Sonnet", defaultConfig.modelShortName)
        assertEquals("bypassPermissions", defaultConfig.permissionMode)
        assertTrue(defaultConfig.dangerouslySkipPermissions)
        assertEquals(2048, defaultConfig.thinkingTokens)
        assertFalse(defaultConfig.continueSession)
        assertEquals("Autonomous", defaultConfig.displayPermissionMode)
        assertEquals("2K", defaultConfig.displayThinking)
        assertEquals("hybrid-workspace", defaultConfig.displayScope)

        val planConfig = defaultConfig.copy(
            permissionMode = "planOnly",
            thinkingTokens = 8000,
            targetWorkspaceSubpath = "pocket-assistant"
        )
        assertEquals("Plan Only", planConfig.displayPermissionMode)
        assertEquals("8K", planConfig.displayThinking)
        assertEquals("pocket-assistant", planConfig.displayScope)

        val safeConfig = defaultConfig.copy(
            permissionMode = "acceptNonDestructive",
            thinkingTokens = 0,
            targetWorkspaceSubpath = "scripts"
        )
        assertEquals("Safe Read", safeConfig.displayPermissionMode)
        assertEquals("Off", safeConfig.displayThinking)
        assertEquals("scripts", safeConfig.displayScope)
    }

    @Test
    fun testBuildAssistantSystemPrompt_customAndFallbackDefaults() {
        val custom = buildAssistantSystemPrompt("  Atlas  ", "  a concise Rust systems engineer  ")
        assertTrue(custom.contains("Your name is \"Atlas\""))
        assertTrue(custom.contains("a concise Rust systems engineer"))
        assertTrue(custom.contains("Always identify yourself as Atlas when asked"))

        val fallback = buildAssistantSystemPrompt("   ", "")
        assertTrue(fallback.contains("Your name is \"$DEFAULT_ASSISTANT_NAME\""))
        assertTrue(fallback.contains(DEFAULT_ASSISTANT_PERSONA))
        assertTrue(fallback.contains("Always identify yourself as $DEFAULT_ASSISTANT_NAME when asked"))
    }
}
