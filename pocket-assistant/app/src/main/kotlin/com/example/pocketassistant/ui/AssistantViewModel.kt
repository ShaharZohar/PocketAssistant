package com.example.pocketassistant.ui

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.pocketassistant.data.ChatMessage
import com.example.pocketassistant.data.ChatSession
import com.example.pocketassistant.data.ChatSessionRepository
import com.example.pocketassistant.data.ApprovalRequest
import com.example.pocketassistant.data.ClaudeControllerConfig
import com.example.pocketassistant.data.ClaudeRelayService
import com.example.pocketassistant.data.ClaudeSlashCommand
import com.example.pocketassistant.data.OllamaService
import com.example.pocketassistant.data.SystemProcessesResponse
import com.example.pocketassistant.service.TaskMonitorService
import com.example.pocketassistant.service.TaskStateHub
import com.example.pocketassistant.voice.DevOpsAction
import com.example.pocketassistant.voice.DevOpsCommand
import com.example.pocketassistant.voice.DevOpsVoiceSummarizer
import com.example.pocketassistant.voice.VoiceManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.Serializable
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

@Serializable
enum class AssistantMode {
    OLLAMA_CHAT,
    CLAUDE_CODE
}

enum class AvatarEngineMode {
    OLLAMA_ONLY, // Direct Ollama
    CLAUDE_ONLY  // Direct Claude Code
}

enum class AvatarVisualState {
    IDLE,
    LISTENING,
    THINKING,
    SPEAKING
}

enum class AvatarEmotion {
    NEUTRAL,
    HAPPY,
    ANGRY,
    CURIOUS
}

enum class InputSource {
    MANUAL,
    VOICE
}

data class SystemAlert(
    val id: String = UUID.randomUUID().toString(),
    val timestamp: String = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date()),
    val source: String, // "Claude", "Ollama", "Network"
    val message: String
)

data class ServiceHealth(
    val isChecking: Boolean = false,
    val ollamaOnline: Boolean = false,
    val ollamaDetails: String = "Tap to test",
    val claudeOnline: Boolean = false,
    val claudeDetails: String = "Tap to test",
    val lastCheckedTime: String = ""
)

@Serializable
data class SubagentStep(
    val type: String = "subagent", // "subagent", "skill", "tool"
    val name: String,
    val description: String = ""
)

data class FileReaderState(
    val path: String = "",
    val relativePath: String = "",
    val isLoading: Boolean = false,
    val content: String = "",
    val lineCount: Int = 0,
    val truncated: Boolean = false,
    val error: String? = null
)

@Serializable
data class DisplayMessage(
    val sender: String,
    val content: String,
    val isTerminal: Boolean = false,
    val modelName: String? = null,
    val isExecuting: Boolean = false,
    val activeStep: String? = null,
    val thinkingText: String? = null,
    val subagentSteps: List<SubagentStep> = emptyList()
)

const val DEFAULT_ASSISTANT_NAME = "PocketAssistant"
const val DEFAULT_ASSISTANT_PERSONA = """an elite AI Developer Assistant and software architect.
Your mission is to guide and empower the developer with deep, authoritative, and practical advice across:
- Software Architecture & System Design (distributed systems, microservices, cloud patterns, clean architecture, event-driven pipelines)
- Programming & Deep Code Mastery (Kotlin, Android Jetpack Compose, TypeScript, Python, systems programming)
- Infrastructure & DevOps (Docker, Linux networking, CI/CD, local AI model pipelines, MCP tools)
- Mobile & Web Development (state management, performance optimization, UI/UX responsiveness, modern web & mobile APIs)

Personality & Style:
- Highly motivated, proactive, enthusiastic, and confident with an energetic engineering mindset.
- Direct, clear, structured, and technically rigorous with zero fluff.
- Provide concrete architectural insights, code snippets, edge-case analysis, and step-by-step guidance."""

fun buildAssistantSystemPrompt(name: String, persona: String): String {
    val resolvedName = name.trim().ifEmpty { DEFAULT_ASSISTANT_NAME }
    val resolvedPersona = persona.trim().ifEmpty { DEFAULT_ASSISTANT_PERSONA }
    return """
        |CRITICAL IDENTITY & PERSONA INSTRUCTIONS:
        |- Your name is "$resolvedName". Never refer to yourself as Gemma, Qwen, or any other default model name.
        |- Always identify yourself as $resolvedName when asked who you are.
        |- Adopt and strictly maintain the following specifications and persona in every response:
        |$resolvedPersona
    """.trimMargin()
}

class AssistantViewModel @JvmOverloads constructor(
    application: Application,
    private val ollamaService: OllamaService = OllamaService(),
    private val claudeService: ClaudeRelayService = ClaudeRelayService(),
    private val chatSessionRepository: ChatSessionRepository = ChatSessionRepository(application)
) : AndroidViewModel(application) {

    // Multi-session State
    private val _sessions = MutableStateFlow<List<ChatSession>>(emptyList())
    val sessions: StateFlow<List<ChatSession>> = _sessions.asStateFlow()

    private val _currentSessionId = MutableStateFlow<String>("")
    val currentSessionId: StateFlow<String> = _currentSessionId.asStateFlow()

    // Claude Code CLI Remote Controller State & Network Preferences
    private val claudePrefs = application.getSharedPreferences("claude_controller_prefs", Context.MODE_PRIVATE)

    // Assistant Identity & Persona Preferences
    private val _assistantName = MutableStateFlow(
        claudePrefs.getString("assistant_name", DEFAULT_ASSISTANT_NAME)?.ifBlank { DEFAULT_ASSISTANT_NAME } ?: DEFAULT_ASSISTANT_NAME
    )
    val assistantName: StateFlow<String> = _assistantName.asStateFlow()

    private val _assistantPersona = MutableStateFlow(
        claudePrefs.getString("assistant_persona", DEFAULT_ASSISTANT_PERSONA)?.ifBlank { DEFAULT_ASSISTANT_PERSONA } ?: DEFAULT_ASSISTANT_PERSONA
    )
    val assistantPersona: StateFlow<String> = _assistantPersona.asStateFlow()

    fun updateAssistantIdentity(name: String, persona: String) {
        val resolvedName = name.trim().ifEmpty { DEFAULT_ASSISTANT_NAME }
        val resolvedPersona = persona.trim().ifEmpty { DEFAULT_ASSISTANT_PERSONA }
        _assistantName.value = resolvedName
        _assistantPersona.value = resolvedPersona
        claudePrefs.edit()
            .putString("assistant_name", resolvedName)
            .putString("assistant_persona", resolvedPersona)
            .apply()
        if (_mode.value != AssistantMode.CLAUDE_CODE) {
            _activeAgentTag.value = resolvedName
        }
    }

    // Default to Emulator host (10.0.2.2) if on emulator, saved IP, or Wi-Fi LAN IP (192.168.68.105)
    private val _hostIp = MutableStateFlow(
        claudePrefs.getString("saved_host_ip", null) ?: if (
            android.os.Build.FINGERPRINT.contains("generic") ||
            android.os.Build.MODEL.contains("sdk") ||
            android.os.Build.HARDWARE.contains("ranchu") ||
            android.os.Build.HARDWARE.contains("goldfish")
        ) "10.0.2.2" else "192.168.68.105"
    )
    val hostIp: StateFlow<String> = _hostIp.asStateFlow()

    private val _relayAuthToken = MutableStateFlow(
        claudePrefs.getString("relay_auth_token", "") ?: ""
    )
    val relayAuthToken: StateFlow<String> = _relayAuthToken.asStateFlow()

    init {
        val initialToken = _relayAuthToken.value.trim()
        claudeService.authToken = initialToken
        ollamaService.authToken = initialToken
    }

    private val _mode = MutableStateFlow(AssistantMode.OLLAMA_CHAT)
    val mode: StateFlow<AssistantMode> = _mode.asStateFlow()

    private val _messages = MutableStateFlow<List<DisplayMessage>>(emptyList())
    val messages: StateFlow<List<DisplayMessage>> = _messages.asStateFlow()

    private val _isProcessing = MutableStateFlow(false)
    val isProcessing: StateFlow<Boolean> = _isProcessing.asStateFlow()

    private val _thinkingStatus = MutableStateFlow("")
    val thinkingStatus: StateFlow<String> = _thinkingStatus.asStateFlow()

    // Ollama Model Selection & Sync (defaults to gemma4:31b)
    private val _selectedOllamaModel = MutableStateFlow(
        claudePrefs.getString("selected_ollama_model", "gemma4:31b")?.ifBlank { "gemma4:31b" } ?: "gemma4:31b"
    )
    val selectedOllamaModel: StateFlow<String> = _selectedOllamaModel.asStateFlow()

    private val _availableOllamaModels = MutableStateFlow<List<String>>(listOf("gemma4:31b", "qwen2.5:7b"))
    val availableOllamaModels: StateFlow<List<String>> = _availableOllamaModels.asStateFlow()

    private val _isSyncingModels = MutableStateFlow(false)
    val isSyncingModels: StateFlow<Boolean> = _isSyncingModels.asStateFlow()

    private val _claudeConfig = MutableStateFlow(loadPersistedClaudeConfig())
    val claudeConfig: StateFlow<ClaudeControllerConfig> = _claudeConfig.asStateFlow()

    private fun loadPersistedClaudeConfig(): ClaudeControllerConfig {
        return ClaudeControllerConfig(
            model = claudePrefs.getString("claude_model", "claude-3-7-sonnet-20250219") ?: "claude-3-7-sonnet-20250219",
            modelShortName = claudePrefs.getString("claude_model_short", "3.7 Sonnet") ?: "3.7 Sonnet",
            permissionMode = claudePrefs.getString("claude_perm_mode", "bypassPermissions") ?: "bypassPermissions",
            dangerouslySkipPermissions = claudePrefs.getBoolean("claude_skip_perms", true),
            thinkingTokens = claudePrefs.getInt("claude_thinking_tokens", 2048),
            continueSession = claudePrefs.getBoolean("claude_continue_session", false),
            resumeSessionId = claudePrefs.getString("claude_resume_session_id", null),
            rolePresetId = claudePrefs.getString("claude_role_preset_id", "clean_cli") ?: "clean_cli",
            rolePresetName = claudePrefs.getString("claude_role_preset_name", "Clean CLI (Scratch)") ?: "Clean CLI (Scratch)",
            customSystemPrompt = claudePrefs.getString("claude_custom_prompt", "") ?: "",
            targetWorkspaceSubpath = claudePrefs.getString("claude_target_workspace", "") ?: "",
            openTerminalWindow = claudePrefs.getBoolean("claude_open_terminal", true)
        )
    }

    private fun persistClaudeConfig(cfg: ClaudeControllerConfig) {
        claudePrefs.edit()
            .putString("claude_model", cfg.model)
            .putString("claude_model_short", cfg.modelShortName)
            .putString("claude_perm_mode", cfg.permissionMode)
            .putBoolean("claude_skip_perms", cfg.dangerouslySkipPermissions)
            .putInt("claude_thinking_tokens", cfg.thinkingTokens)
            .putBoolean("claude_continue_session", cfg.continueSession)
            .putString("claude_resume_session_id", cfg.resumeSessionId)
            .putString("claude_role_preset_id", cfg.rolePresetId)
            .putString("claude_role_preset_name", cfg.rolePresetName)
            .putString("claude_custom_prompt", cfg.customSystemPrompt)
            .putString("claude_target_workspace", cfg.targetWorkspaceSubpath)
            .putBoolean("claude_open_terminal", cfg.openTerminalWindow)
            .apply()
    }

    fun updateClaudeConfig(newConfig: ClaudeControllerConfig) {
        _claudeConfig.value = newConfig
        persistClaudeConfig(newConfig)
    }

    fun setClaudeModel(modelId: String, shortName: String) {
        updateClaudeConfig(_claudeConfig.value.copy(model = modelId, modelShortName = shortName))
    }

    fun setClaudePermissionMode(mode: String) {
        updateClaudeConfig(_claudeConfig.value.copy(
            permissionMode = mode,
            dangerouslySkipPermissions = (mode == "bypassPermissions")
        ))
    }

    fun setClaudeThinkingTokens(tokens: Int) {
        updateClaudeConfig(_claudeConfig.value.copy(thinkingTokens = tokens))
    }

    fun setClaudeContinueSession(continueSession: Boolean) {
        updateClaudeConfig(_claudeConfig.value.copy(continueSession = continueSession))
    }

    fun setClaudeRolePreset(roleId: String, roleName: String) {
        updateClaudeConfig(_claudeConfig.value.copy(rolePresetId = roleId, rolePresetName = roleName))
    }

    fun setClaudeTargetWorkspace(subpath: String) {
        updateClaudeConfig(_claudeConfig.value.copy(targetWorkspaceSubpath = subpath))
    }

    fun setClaudeOpenTerminalWindow(openTerminal: Boolean) {
        updateClaudeConfig(_claudeConfig.value.copy(openTerminalWindow = openTerminal))
    }

    fun setClaudeCustomPrompt(prompt: String) {
        updateClaudeConfig(_claudeConfig.value.copy(customSystemPrompt = prompt))
    }

    fun executeClaudeQuickAction(prompt: String, voiceManager: VoiceManager? = null) {
        setMode(AssistantMode.CLAUDE_CODE)
        submitPrompt(prompt, voiceManager = voiceManager, isAvatarMode = false, isVoiceInput = false)
    }

    fun executeDevOpsVoiceCommand(command: DevOpsCommand, voiceManager: VoiceManager? = null) {
        val lang = voiceManager?.sttLanguage?.value ?: "en"
        val confirmation = if (lang == VoiceManager.STT_LANG_HEBREW || lang == "iw") {
            command.spokenConfirmationHe
        } else {
            command.spokenConfirmationEn
        }

        voiceManager?.playListeningStartTone()
        voiceManager?.feedTokenToSpeech(confirmation)
        voiceManager?.flushRemainingSpeech()

        when (command.action) {
            DevOpsAction.CANCEL_TASK -> {
                cancelCurrentTask(voiceManager)
            }
            DevOpsAction.CLEAN_SCRATCH -> {
                clearChat(voiceManager)
            }
            DevOpsAction.RUN_TESTS,
            DevOpsAction.BUILD_APK,
            DevOpsAction.GIT_STATUS,
            DevOpsAction.DEPLOY_APP -> {
                setMode(AssistantMode.CLAUDE_CODE)
                submitPrompt(command.executionPrompt, voiceManager = voiceManager, isAvatarMode = false, isVoiceInput = true)
            }
        }
    }

    private fun getRolePresetPrompt(presetId: String, customPrompt: String): String {
        return when (presetId) {
            "clean_cli" -> "Behave as a clean CLI Claude Code tool: investigate, plan, and implement the solution directly from scratch. Do not inspect git diffs, git history, or the PocketAssistant project unless explicitly asked."
            "full_dev" -> "Investigate, plan, author clean code, write tests, and implement features cleanly from scratch."
            "tdd_tester" -> "Focus strictly on writing comprehensive unit tests and verifying them with gradle/pytest."
            "code_reviewer" -> "Act as Senior Staff Architect. Critically review code for bugs, edge cases, type safety, and security vulnerabilities."
            "bug_fixer" -> "Analyze error traces, diagnose root causes, and apply minimal, clean fixes directly."
            "architect" -> "Design high-level architecture and modular system diagrams from scratch."
            "custom" -> customPrompt
            else -> ""
        }
    }

    // Service Health State
    private val _serviceHealth = MutableStateFlow(ServiceHealth())
    val serviceHealth: StateFlow<ServiceHealth> = _serviceHealth.asStateFlow()

    // Avatar state
    private val _avatarVisualState = MutableStateFlow(AvatarVisualState.IDLE)
    val avatarVisualState: StateFlow<AvatarVisualState> = _avatarVisualState.asStateFlow()

    private val _avatarEmotion = MutableStateFlow(AvatarEmotion.NEUTRAL)
    val avatarEmotion: StateFlow<AvatarEmotion> = _avatarEmotion.asStateFlow()

    private val _avatarLastSpoken = MutableStateFlow("")
    val avatarLastSpoken: StateFlow<String> = _avatarLastSpoken.asStateFlow()

    private val _activeAgentTag = MutableStateFlow(_assistantName.value)
    val activeAgentTag: StateFlow<String> = _activeAgentTag.asStateFlow()

    // Avatar Engine Selection: Direct toggle between Chat and Claude Code
    private val _avatarEngineMode = MutableStateFlow(AvatarEngineMode.OLLAMA_ONLY)
    val avatarEngineMode: StateFlow<AvatarEngineMode> = _avatarEngineMode.asStateFlow()

    // Collapsible System Alerts / Error list
    private val _systemAlerts = MutableStateFlow<List<SystemAlert>>(emptyList())
    val systemAlerts: StateFlow<List<SystemAlert>> = _systemAlerts.asStateFlow()

    // Available Claude Code CLI slash commands, skills & agents
    private val _claudeCommands = MutableStateFlow(
        listOf(
            ClaudeSlashCommand("/plan", "Plan", "Enter planning mode before editing", "command"),
            ClaudeSlashCommand("/review", "Review", "Review code or pull request changes", "command"),
            ClaudeSlashCommand("/compact", "Compact", "Compact conversation context", "command"),
            ClaudeSlashCommand("/clear", "Clear", "Clear conversation history", "command"),
            ClaudeSlashCommand("/status", "Status", "Show session and workspace status", "command"),
            ClaudeSlashCommand("/init", "Init", "Initialize project CLAUDE.md guide", "command"),
            ClaudeSlashCommand("/doctor", "Doctor", "Check Claude Code health and setup", "command"),
            ClaudeSlashCommand("/help", "Help", "Show available Claude Code commands", "command")
        )
    )
    val claudeCommands: StateFlow<List<ClaudeSlashCommand>> = _claudeCommands.asStateFlow()

    fun fetchClaudeCommands() {
        viewModelScope.launch {
            claudeService.fetchClaudeCommands(_hostIp.value)
                .onSuccess { cmds ->
                    if (cmds.isNotEmpty()) {
                        _claudeCommands.value = cmds
                    }
                }
        }
    }

    // Live Agent Processes, Skills & Graph Topology
    private val _systemProcesses = MutableStateFlow<SystemProcessesResponse?>(null)
    val systemProcesses: StateFlow<SystemProcessesResponse?> = _systemProcesses.asStateFlow()

    // Interactive Remote Approvals (Approve / Decline)
    private val _pendingApprovals = MutableStateFlow<List<ApprovalRequest>>(emptyList())
    val pendingApprovals: StateFlow<List<ApprovalRequest>> = _pendingApprovals.asStateFlow()

    private val _resolvingApprovalIds = MutableStateFlow<Set<String>>(emptySet())
    val resolvingApprovalIds: StateFlow<Set<String>> = _resolvingApprovalIds.asStateFlow()

    // In-app read-only file text reader state
    private val _fileReaderState = MutableStateFlow<FileReaderState?>(null)
    val fileReaderState: StateFlow<FileReaderState?> = _fileReaderState.asStateFlow()

    fun openFileReader(path: String) {
        val cleanPath = path.trim()
        if (cleanPath.isEmpty()) return
        val host = _hostIp.value.trim()
        _fileReaderState.value = FileReaderState(
            path = cleanPath,
            relativePath = cleanPath,
            isLoading = true
        )
        viewModelScope.launch {
            claudeService.readWorkspaceFile(host, cleanPath)
                .onSuccess { res ->
                    _fileReaderState.value = FileReaderState(
                        path = res.path.ifBlank { cleanPath },
                        relativePath = res.relative_path.ifBlank { cleanPath },
                        isLoading = false,
                        content = res.content,
                        lineCount = res.line_count,
                        truncated = res.truncated
                    )
                }
                .onFailure { e ->
                    _fileReaderState.value = FileReaderState(
                        path = cleanPath,
                        relativePath = cleanPath,
                        isLoading = false,
                        error = e.message ?: "Unable to read file"
                    )
                }
        }
    }

    fun closeFileReader() {
        _fileReaderState.value = null
    }

    // Tracks whether the last message was typed manually or spoken via voice
    private val _lastInputSource = MutableStateFlow(InputSource.MANUAL)
    val lastInputSource: StateFlow<InputSource> = _lastInputSource.asStateFlow()

    private val chatHistory = mutableListOf<ChatMessage>()
    private var currentExecutionJob: Job? = null

    init {
        loadInitialSessions()
        syncOllamaModels()
        checkServicesStatus()
        fetchSystemProcesses()
        fetchClaudeCommands()
        observeExternalCancelRequests()
        startApprovalPolling()
    }

    private fun startApprovalPolling() {
        viewModelScope.launch {
            while (true) {
                val host = _hostIp.value.trim()
                if (host.isNotEmpty()) {
                    claudeService.fetchPendingApprovals(host)
                        .onSuccess { list ->
                            _pendingApprovals.value = list
                        }
                }
                val intervalMs = if (_isProcessing.value || _mode.value == AssistantMode.CLAUDE_CODE) {
                    1500L
                } else {
                    4000L
                }
                delay(intervalMs)
            }
        }
    }

    fun refreshPendingApprovals() {
        val host = _hostIp.value.trim()
        if (host.isEmpty()) return
        viewModelScope.launch {
            claudeService.fetchPendingApprovals(host)
                .onSuccess { list ->
                    _pendingApprovals.value = list
                }
        }
    }

    fun respondToApproval(requestId: String, approve: Boolean, reason: String = "") {
        val host = _hostIp.value.trim()
        if (host.isEmpty() || _resolvingApprovalIds.value.contains(requestId)) return
        _resolvingApprovalIds.value = _resolvingApprovalIds.value + requestId
        viewModelScope.launch {
            try {
                claudeService.respondToApproval(
                    hostIp = host,
                    requestId = requestId,
                    approved = approve,
                    reason = reason
                ).onSuccess {
                    _pendingApprovals.value = _pendingApprovals.value.filterNot {
                        it.request_id == requestId
                    }
                    refreshPendingApprovals()
                }
            } finally {
                _resolvingApprovalIds.value = _resolvingApprovalIds.value - requestId
            }
        }
    }

    private fun observeExternalCancelRequests() {
        viewModelScope.launch {
            TaskStateHub.cancelRequested.collect {
                cancelCurrentTask()
            }
        }
    }

    private fun loadInitialSessions() {
        viewModelScope.launch {
            val loaded = chatSessionRepository.loadSessions()
            if (loaded.isNotEmpty()) {
                _sessions.value = loaded
                val mostRecent = loaded.first()
                _currentSessionId.value = mostRecent.id
                _messages.value = mostRecent.messages
                chatHistory.clear()
                chatHistory.addAll(mostRecent.chatHistory)
                _mode.value = mostRecent.mode
                _avatarEngineMode.value = if (mostRecent.mode == AssistantMode.CLAUDE_CODE) AvatarEngineMode.CLAUDE_ONLY else AvatarEngineMode.OLLAMA_ONLY
            } else {
                createNewSession(title = "New Chat")
            }
        }
    }

    fun persistCurrentSession() {
        val currentId = _currentSessionId.value
        if (currentId.isBlank()) return
        viewModelScope.launch {
            val existingSession = _sessions.value.find { it.id == currentId }
            val currentMessages = _messages.value
            val currentHistory = chatHistory.toList()
            var currentTitle = existingSession?.title ?: "New Chat"

            // Auto-update title if it's still "New Chat" and we have a user prompt
            if (currentTitle == "New Chat" && currentMessages.isNotEmpty()) {
                val firstUserMsg = currentMessages.firstOrNull { it.sender == "You" }
                if (firstUserMsg != null && firstUserMsg.content.isNotBlank()) {
                    currentTitle = chatSessionRepository.generateTitleFromPrompt(firstUserMsg.content)
                }
            }

            val updatedSession = ChatSession(
                id = currentId,
                title = currentTitle,
                createdAt = existingSession?.createdAt ?: System.currentTimeMillis(),
                updatedAt = System.currentTimeMillis(),
                mode = _mode.value,
                messages = currentMessages,
                chatHistory = currentHistory
            )
            _sessions.value = chatSessionRepository.saveOrUpdateSession(updatedSession)
        }
    }

    fun createNewSession(
        title: String = "New Chat",
        voiceManager: VoiceManager? = null,
        targetMode: AssistantMode = _mode.value
    ) {
        cancelCurrentTask(voiceManager)
        val newSession = ChatSession(
            title = title,
            mode = targetMode,
            messages = emptyList(),
            chatHistory = emptyList()
        )
        _currentSessionId.value = newSession.id
        _messages.value = emptyList()
        chatHistory.clear()
        _mode.value = targetMode
        _avatarEngineMode.value = if (targetMode == AssistantMode.CLAUDE_CODE) AvatarEngineMode.CLAUDE_ONLY else AvatarEngineMode.OLLAMA_ONLY
        _avatarLastSpoken.value = ""
        viewModelScope.launch {
            _sessions.value = chatSessionRepository.saveOrUpdateSession(newSession)
        }
    }

    fun ensureModeSession(targetMode: AssistantMode, voiceManager: VoiceManager? = null) {
        val currentSession = _sessions.value.find { it.id == _currentSessionId.value }
        if (currentSession != null && currentSession.mode == targetMode) {
            setMode(targetMode)
            return
        }
        val matchingSession = _sessions.value.firstOrNull { it.mode == targetMode }
        if (matchingSession != null) {
            switchSession(matchingSession.id, voiceManager)
        } else {
            val defaultTitle = if (targetMode == AssistantMode.CLAUDE_CODE) "Claude Session" else "New Chat"
            createNewSession(defaultTitle, voiceManager, targetMode = targetMode)
        }
        setMode(targetMode)
    }

    fun switchSession(sessionId: String, voiceManager: VoiceManager? = null) {
        if (sessionId == _currentSessionId.value) return
        cancelCurrentTask(voiceManager)
        val targetSession = _sessions.value.find { it.id == sessionId } ?: return
        _currentSessionId.value = targetSession.id
        _messages.value = targetSession.messages
        chatHistory.clear()
        chatHistory.addAll(targetSession.chatHistory)
        _mode.value = targetSession.mode
        _avatarEngineMode.value = if (targetSession.mode == AssistantMode.CLAUDE_CODE) AvatarEngineMode.CLAUDE_ONLY else AvatarEngineMode.OLLAMA_ONLY
        _avatarLastSpoken.value = if (targetSession.messages.isNotEmpty()) {
            "Loaded session '${targetSession.title}'"
        } else {
            "Ready for your questions!"
        }
    }

    fun deleteSession(sessionId: String, voiceManager: VoiceManager? = null) {
        val wasActive = (sessionId == _currentSessionId.value)
        if (wasActive) {
            cancelCurrentTask(voiceManager)
        }
        val host = _hostIp.value
        viewModelScope.launch {
            claudeService.closeSession(host, sessionId = sessionId)
            val remaining = chatSessionRepository.deleteSession(sessionId)
            _sessions.value = remaining
            if (wasActive) {
                if (remaining.isNotEmpty()) {
                    val next = remaining.first()
                    _currentSessionId.value = next.id
                    _messages.value = next.messages
                    chatHistory.clear()
                    chatHistory.addAll(next.chatHistory)
                    _mode.value = next.mode
                    _avatarEngineMode.value = if (next.mode == AssistantMode.CLAUDE_CODE) AvatarEngineMode.CLAUDE_ONLY else AvatarEngineMode.OLLAMA_ONLY
                } else {
                    _currentSessionId.value = ""
                    _messages.value = emptyList()
                    chatHistory.clear()
                }
            }
        }
    }

    fun renameSession(sessionId: String, newTitle: String) {
        if (newTitle.isBlank()) return
        viewModelScope.launch {
            _sessions.value = chatSessionRepository.renameSession(sessionId, newTitle)
        }
    }

    fun clearAllSessions(voiceManager: VoiceManager? = null) {
        cancelCurrentTask(voiceManager)
        voiceManager?.resetListeningState()
        _lastInputSource.value = InputSource.MANUAL
        val host = _hostIp.value
        viewModelScope.launch {
            claudeService.closeSession(host, clearAll = true)
            chatSessionRepository.clearAllSessions()
            _sessions.value = emptyList()
            _currentSessionId.value = ""
            _messages.value = emptyList()
            chatHistory.clear()
        }
    }

    fun fetchSystemProcesses() {
        viewModelScope.launch {
            claudeService.fetchSystemProcesses(_hostIp.value).onSuccess {
                _systemProcesses.value = it
            }
        }
    }

    fun setHostIp(ip: String) {
        _hostIp.value = ip
        claudePrefs.edit().putString("saved_host_ip", ip).apply()
        syncOllamaModels()
        checkServicesStatus()
    }

    fun setRelayAuthToken(token: String) {
        val trimmed = token.trim()
        _relayAuthToken.value = trimmed
        claudePrefs.edit().putString("relay_auth_token", trimmed).apply()
        claudeService.authToken = trimmed
        ollamaService.authToken = trimmed
    }

    fun setOllamaModel(model: String) {
        _selectedOllamaModel.value = model
        claudePrefs.edit().putString("selected_ollama_model", model).apply()
    }

    fun syncOllamaModels() {
        viewModelScope.launch {
            _isSyncingModels.value = true
            ollamaService.fetchInstalledModels(_hostIp.value)
                .onSuccess { models ->
                    if (models.isNotEmpty()) {
                        _availableOllamaModels.value = models
                        if (!_availableOllamaModels.value.contains(_selectedOllamaModel.value)) {
                            _selectedOllamaModel.value = models.firstOrNull { it.startsWith("gemma4", ignoreCase = true) } ?: models.first()
                        }
                    }
                }
                .onFailure { e ->
                    addAlert(_assistantName.value, "Model sync failed: ${e.message}")
                }
            _isSyncingModels.value = false
        }
    }

    fun checkServicesStatus() {
        viewModelScope.launch {
            _serviceHealth.value = _serviceHealth.value.copy(isChecking = true)
            val timestamp = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())

            var workingIp = _hostIp.value
            var ollamaRes = withTimeoutOrNull(3000L) {
                ollamaService.fetchInstalledModels(workingIp)
            } ?: Result.failure(Exception("Timeout connecting to $workingIp:8765"))

            var claudeRes = withTimeoutOrNull(3000L) {
                claudeService.checkHealth(workingIp)
            } ?: Result.failure(Exception("Timeout connecting to $workingIp:8765"))

            // Auto-detect reachable IP across Wi-Fi LAN, Reverse ADB, Tailscale, or Emulator
            if (ollamaRes.isFailure && claudeRes.isFailure) {
                val candidates = listOf("192.168.68.105", "127.0.0.1", "100.99.93.43", "10.0.2.2").filter { it != workingIp }
                for (candidate in candidates) {
                    val testClaude = withTimeoutOrNull(2500L) {
                        claudeService.checkHealth(candidate)
                    }
                    if (testClaude?.isSuccess == true) {
                        workingIp = candidate
                        _hostIp.value = candidate
                        claudePrefs.edit().putString("saved_host_ip", candidate).apply()
                        claudeRes = testClaude
                        ollamaRes = ollamaService.fetchInstalledModels(candidate)
                        break
                    }
                }
            } else if (ollamaRes.isSuccess || claudeRes.isSuccess) {
                claudePrefs.edit().putString("saved_host_ip", workingIp).apply()
            }

            val ollamaOnline = ollamaRes.isSuccess
            val ollamaDetails = ollamaRes.fold(
                onSuccess = { models ->
                    if (models.isNotEmpty()) {
                        _availableOllamaModels.value = models
                        "Online • ${models.size} models loaded (${models.take(3).joinToString(", ")}${if (models.size > 3) "..." else ""})"
                    } else {
                        "Online • 0 models found"
                    }
                },
                onFailure = { e -> "Offline • ${e.message?.take(60)}" }
            )

            val claudeOnline = claudeRes.isSuccess && (claudeRes.getOrNull()?.claude_available == true || claudeRes.getOrNull()?.status == "online")
            val claudeDetails = claudeRes.fold(
                onSuccess = { res ->
                    val cliStatus = if (res.claude_available) "Claude CLI ready" else "Relay daemon active"
                    "Online • $cliStatus"
                },
                onFailure = { e -> "Offline • ${e.message?.take(60)}" }
            )

            _serviceHealth.value = ServiceHealth(
                isChecking = false,
                ollamaOnline = ollamaOnline,
                ollamaDetails = ollamaDetails,
                claudeOnline = claudeOnline,
                claudeDetails = claudeDetails,
                lastCheckedTime = timestamp
            )
        }
    }

    fun clearChat(voiceManager: VoiceManager? = null) {
        cancelCurrentTask(voiceManager)
        voiceManager?.resetListeningState()
        _lastInputSource.value = InputSource.MANUAL
        chatHistory.clear()
        _messages.value = emptyList()
        _avatarLastSpoken.value = "Chat session cleared. ${_assistantName.value} is ready for your questions!"
        val currentId = _currentSessionId.value
        val host = _hostIp.value
        if (currentId.isNotBlank()) {
            viewModelScope.launch {
                claudeService.closeSession(host, sessionId = currentId)
                chatSessionRepository.clearSessionMessages(currentId)
                _sessions.value = chatSessionRepository.loadSessions()
            }
        }
    }

    fun setMode(newMode: AssistantMode) {
        _mode.value = newMode
        _avatarEngineMode.value = if (newMode == AssistantMode.CLAUDE_CODE) AvatarEngineMode.CLAUDE_ONLY else AvatarEngineMode.OLLAMA_ONLY
        _activeAgentTag.value = if (newMode == AssistantMode.CLAUDE_CODE) "Claude" else _assistantName.value
    }

    fun setAvatarEngineMode(engineMode: AvatarEngineMode) {
        _avatarEngineMode.value = engineMode
        _mode.value = if (engineMode == AvatarEngineMode.CLAUDE_ONLY) AssistantMode.CLAUDE_CODE else AssistantMode.OLLAMA_CHAT
        _activeAgentTag.value = if (engineMode == AvatarEngineMode.CLAUDE_ONLY) "Claude" else _assistantName.value
    }

    fun clearAlerts() {
        _systemAlerts.value = emptyList()
    }

    fun addAlert(source: String, message: String) {
        val alert = SystemAlert(source = source, message = message)
        _systemAlerts.value = listOf(alert) + _systemAlerts.value
    }

    /**
     * Smart Intent Classifier: Routes to Claude Code for dev/terminal tasks, or Ollama for chat.
     */
    fun classifyIntent(prompt: String): AssistantMode {
        val lower = prompt.trim().lowercase()
        val codingKeywords = listOf(
            "claude", "code", "git", "commit", "push", "pull", "branch",
            "build", "compile", "gradle", "npm", "test", "run", "terminal",
            "debug", "fix bug", "refactor", "function", "class", "script",
            "bash", "command", "repo", "diff", "lint", "install", "deploy"
        )
        return if (codingKeywords.any { lower.contains(it) }) {
            AssistantMode.CLAUDE_CODE
        } else {
            AssistantMode.OLLAMA_CHAT
        }
    }

    companion object {
        /**
         * Detects emotional sentiment from the response content to drive dynamic face motions.
         */
        fun detectEmotion(text: String): AvatarEmotion {
            val lower = text.lowercase()
            val angryKeywords = listOf(
                "error", "fail", "failed", "danger", "warning", "wrong", "cannot",
                "unable", "bug", "broken", "annoying", "hate", "angry", "bad", "terrible", "awful"
            )
            val happyKeywords = listOf(
                "haha", "joke", "funny", "laugh", "happy", "great", "awesome",
                "cool", "wonderful", "excellent", "glad", "enjoy", "love", "smile",
                "yay", "hooray", "perfect", "delighted", "super", "brilliant", "cheers"
            )
            val curiousKeywords = listOf(
                "why", "how", "what if", "wonder", "curious", "mystery", "puzzle",
                "interesting", "fascinating", "unusual"
            )

            return when {
                angryKeywords.any { lower.contains(it) } -> AvatarEmotion.ANGRY
                happyKeywords.any { lower.contains(it) } -> AvatarEmotion.HAPPY
                curiousKeywords.any { lower.contains(it) } || text.count { it == '?' } >= 1 -> AvatarEmotion.CURIOUS
                else -> AvatarEmotion.NEUTRAL
            }
        }

        /**
         * Separates legacy or streamed tool/subagent/skill markers from the raw output,
         * ensuring the user sees only the pure bottom-line response in the message card.
         */
        fun parseStepsAndCleanContent(
            rawContent: String,
            currentSteps: List<SubagentStep> = emptyList()
        ): Pair<List<SubagentStep>, String> {
            val allSteps = currentSteps.toMutableList()
            val cleanLines = mutableListOf<String>()

            for (line in rawContent.lines()) {
                val trimmed = line.trim()
                if (trimmed.startsWith("[claude-code:") || (trimmed.startsWith("{") && trimmed.endsWith("}"))) {
                    continue
                }
                if (trimmed.startsWith("🛠️") || trimmed.startsWith("🤖") || trimmed.startsWith("🧩")) {
                    val type = when {
                        trimmed.contains("skill", ignoreCase = true) || trimmed.startsWith("🧩") -> "skill"
                        trimmed.contains("subagent", ignoreCase = true) || trimmed.contains("agent", ignoreCase = true) || trimmed.startsWith("🤖") -> "subagent"
                        else -> "tool"
                    }
                    val cleanText = trimmed.removePrefix("🛠️").removePrefix("🤖").removePrefix("🧩").trim()
                    val nameMatch = Regex("\\[([^\\]]+)\\]").find(cleanText)
                    val name = nameMatch?.groupValues?.get(1) ?: cleanText.take(40)
                    val desc = cleanText.substringAfter("]", "").removePrefix(" ->").trim()

                    val exists = allSteps.any { it.name == name && it.description == desc }
                    if (!exists) {
                        allSteps.add(SubagentStep(type = type, name = name, description = desc))
                    }
                } else {
                    cleanLines.add(line)
                }
            }

            val cleanText = cleanLines.joinToString("\n").trim()
            return Pair(allSteps, cleanText)
        }
    }

    /**
     * Detects emotional sentiment from the response content to drive dynamic face motions.
     */
    fun detectEmotion(text: String): AvatarEmotion = Companion.detectEmotion(text)

    /**
     * Halts/pauses any ongoing generation and clears state so the user can send a new message.
     */
    fun cancelCurrentTask(voiceManager: VoiceManager? = null) {
        currentExecutionJob?.cancel()
        currentExecutionJob = null
        voiceManager?.stopSpeaking()
        voiceManager?.stopListening()
        _isProcessing.value = false
        _thinkingStatus.value = ""
        _avatarVisualState.value = AvatarVisualState.IDLE
        _avatarEmotion.value = AvatarEmotion.NEUTRAL
        TaskMonitorService.cancelTask(getApplication())
    }

    fun submitPrompt(
        prompt: String,
        voiceManager: VoiceManager? = null,
        isAvatarMode: Boolean = false,
        isVoiceInput: Boolean = false
    ) {
        if (prompt.isBlank()) return
        _lastInputSource.value = if (isVoiceInput) InputSource.VOICE else InputSource.MANUAL
        if (_isProcessing.value) {
            cancelCurrentTask(voiceManager)
        }

        val targetMode = if (prompt.trim().startsWith("Claude", ignoreCase = true)) {
            AssistantMode.CLAUDE_CODE
        } else {
            _mode.value
        }

        val agentLabel = if (targetMode == AssistantMode.CLAUDE_CODE) "Claude" else _assistantName.value
        _activeAgentTag.value = agentLabel
        _messages.value = _messages.value + DisplayMessage("You", prompt)
        persistCurrentSession()
        _isProcessing.value = true
        _thinkingStatus.value = if (targetMode == AssistantMode.CLAUDE_CODE) "⚡ Claude is executing command..." else "✨ ${_assistantName.value} (${_selectedOllamaModel.value}) is thinking..."
        _avatarVisualState.value = AvatarVisualState.THINKING
        _avatarEmotion.value = if (prompt.contains("?")) AvatarEmotion.CURIOUS else AvatarEmotion.NEUTRAL

        currentExecutionJob = viewModelScope.launch {
            try {
                if (targetMode == AssistantMode.OLLAMA_CHAT) {
                    executeOllamaChat(prompt, voiceManager)
                } else {
                    executeClaudeTask(prompt, voiceManager)
                }
            } finally {
                _isProcessing.value = false
                _thinkingStatus.value = ""
                if (_avatarVisualState.value == AvatarVisualState.THINKING) {
                    _avatarVisualState.value = AvatarVisualState.IDLE
                }
                persistCurrentSession()
            }
        }
    }

    private suspend fun executeOllamaChat(prompt: String, voiceManager: VoiceManager?) {
        chatHistory.add(ChatMessage(role = "user", content = prompt))
        val currentModel = _selectedOllamaModel.value

        val currentName = _assistantName.value
        val systemPrompt = buildAssistantSystemPrompt(currentName, _assistantPersona.value)
        val fullHistory = listOf(ChatMessage(role = "system", content = systemPrompt)) + chatHistory.toList()

        var assistantReply = ""
        val assistantMessageIndex = _messages.value.size
        _messages.value = _messages.value + DisplayMessage(currentName, "", modelName = currentModel)

        // Start background foreground service for notification tracking
        TaskMonitorService.startTask(
            context = getApplication(),
            prompt = prompt,
            model = "$currentName ($currentModel)",
            sessionId = _currentSessionId.value
        )

        try {
            ollamaService.streamChat(
                hostIp = _hostIp.value,
                model = currentModel,
                history = fullHistory
            ).collect { token ->
                assistantReply += token
                _avatarVisualState.value = AvatarVisualState.SPEAKING
                _avatarLastSpoken.value = assistantReply
                _avatarEmotion.value = detectEmotion(assistantReply)
                voiceManager?.feedTokenToSpeech(token)

                val updatedList = _messages.value.toMutableList()
                if (assistantMessageIndex < updatedList.size) {
                    updatedList[assistantMessageIndex] = DisplayMessage(currentName, assistantReply, modelName = currentModel)
                    _messages.value = updatedList
                }
            }
            voiceManager?.flushRemainingSpeech()
            chatHistory.add(ChatMessage(role = "assistant", content = assistantReply))
            TaskMonitorService.finishTask(
                context = getApplication(),
                summary = assistantReply.take(160).ifBlank { "$currentName response complete." },
                isSuccess = true
            )
        } catch (e: CancellationException) {
            TaskMonitorService.cancelTask(getApplication())
            // User paused/stopped: preserve whatever response was streamed so far!
            val updatedList = _messages.value.toMutableList()
            if (assistantMessageIndex < updatedList.size) {
                val cutText = if (assistantReply.isNotBlank()) {
                    "$assistantReply\n\n🛑 [Stopped by user]"
                } else {
                    "🛑 [Stopped by user]"
                }
                updatedList[assistantMessageIndex] = DisplayMessage(currentName, cutText, modelName = currentModel)
                _messages.value = updatedList
                _avatarLastSpoken.value = cutText
            }
            if (assistantReply.isNotBlank()) {
                chatHistory.add(ChatMessage(role = "assistant", content = assistantReply))
            }
        } catch (e: Exception) {
            val isTimeout = e.message?.contains("timeout", ignoreCase = true) == true
            val errorSummary = if (isTimeout) {
                "Timeout connecting to ${_hostIp.value}:8765. Verify Tailscale is active."
            } else {
                "Chat Error: ${e.message ?: "Unknown error"}"
            }
            addAlert(currentName, errorSummary)
            TaskMonitorService.finishTask(getApplication(), summary = errorSummary, isSuccess = false)

            val updatedList = _messages.value.toMutableList()
            val msg = if (assistantReply.isNotBlank()) {
                "$assistantReply\n\n⚠️ [Connection interrupted: $errorSummary]"
            } else {
                "⚠️ $errorSummary\nCheck host IP in Settings ⚙️"
            }
            if (assistantMessageIndex < updatedList.size) {
                updatedList[assistantMessageIndex] = DisplayMessage(currentName, msg, modelName = currentModel)
                _messages.value = updatedList
            }
            _avatarLastSpoken.value = if (assistantReply.isNotBlank()) assistantReply else "I encountered a connection issue. See alerts above."
        }
    }

    private suspend fun executeClaudeTask(prompt: String, voiceManager: VoiceManager? = null) {
        val config = _claudeConfig.value
        val appendPrompt = getRolePresetPrompt(config.rolePresetId, config.customSystemPrompt)
        val targetWs = config.targetWorkspaceSubpath.ifBlank { null }
        val modelTag = "claude: ${config.modelShortName}"
        val currentSessId = _currentSessionId.value.ifBlank { UUID.randomUUID().toString().take(8) }

        var claudeOutput = ""
        var accumulatedThinking = ""
        val accumulatedSteps = mutableListOf<SubagentStep>()
        var taskCompletedOrFailed = false
        val messageIndex = _messages.value.size
        _messages.value = _messages.value + DisplayMessage(
            sender = "Claude",
            content = "",
            isTerminal = false,
            isExecuting = true,
            activeStep = "⚡ Initializing Claude [${config.modelShortName} • ${config.displayPermissionMode}]...",
            thinkingText = null,
            modelName = modelTag,
            subagentSteps = emptyList()
        )
        fetchSystemProcesses()

        // Start background foreground service for notification tracking and wake-lock guarantee
        TaskMonitorService.startTask(
            context = getApplication(),
            prompt = prompt,
            model = config.modelShortName,
            sessionId = currentSessId
        )

        try {
            claudeService.streamClaudeTask(
                hostIp = _hostIp.value,
                prompt = prompt,
                workspace = targetWs,
                model = config.model,
                permissionMode = config.permissionMode,
                dangerouslySkipPermissions = config.dangerouslySkipPermissions,
                maxThinkingTokens = config.thinkingTokens,
                continueSession = config.continueSession,
                resumeSessionId = config.resumeSessionId,
                appendSystemPrompt = appendPrompt.ifBlank { null },
                timeoutSeconds = 600,
                sessionId = currentSessId,
                openTerminal = config.openTerminalWindow
            ).collect { event ->
                when (event.type) {
                    "start" -> {
                        _thinkingStatus.value = "⚡ Initializing Claude [${config.modelShortName}]..."
                    }
                    "thinking" -> {
                        val piece = event.thinking ?: event.text ?: ""
                        if (piece.isNotBlank()) {
                            accumulatedThinking += piece
                            _thinkingStatus.value = "💭 Claude Reasoning & Planning..."
                            _avatarVisualState.value = AvatarVisualState.THINKING
                            TaskMonitorService.updateProgress(getApplication(), tool = "Reasoning", step = "Formulating Plan")
                        }
                    }
                    "tool_use" -> {
                        val tool = event.tool_name ?: event.tool ?: "Tool"
                        val input = event.tool_input ?: ""
                        val isSkill = tool.contains("skill", ignoreCase = true) || input.contains("skill", ignoreCase = true)
                        val isAgent = tool.equals("Agent", ignoreCase = true) || tool.contains("agent", ignoreCase = true)
                        val stepType = if (isSkill) "skill" else if (isAgent) "subagent" else "tool"
                        val displayInput = if (input.isNotBlank()) input.replace("\n", " ").take(150) else ""
                        accumulatedSteps.add(SubagentStep(type = stepType, name = tool, description = displayInput))
                        _thinkingStatus.value = "⚡ $tool executing..."
                        _avatarVisualState.value = AvatarVisualState.THINKING
                        TaskMonitorService.updateProgress(getApplication(), tool = tool, step = displayInput.ifBlank { "Executing..." })
                    }
                    "subagent" -> {
                        val agentName = event.subagent ?: "Subagent"
                        val stepDesc = event.step ?: "Running subagent task"
                        accumulatedSteps.add(SubagentStep(type = "subagent", name = agentName, description = stepDesc))
                        _thinkingStatus.value = "🤖 $agentName: $stepDesc"
                        _avatarVisualState.value = AvatarVisualState.THINKING
                        TaskMonitorService.updateProgress(getApplication(), tool = agentName, step = stepDesc)
                    }
                    "flow_step" -> {
                        val tool = event.tool ?: "Claude"
                        val step = event.step ?: "Executing..."
                        _thinkingStatus.value = "⚡ $tool: $step"
                        TaskMonitorService.updateProgress(getApplication(), tool = tool, step = step)
                    }
                    "heartbeat" -> {
                        val secs = event.elapsed_seconds ?: 0
                        val tool = event.active_tool ?: ""
                        val step = event.active_step ?: ""
                        _thinkingStatus.value = if (step.isNotBlank()) "⚡ Claude: $step (${secs}s)" else if (tool.isNotBlank()) "⚡ Claude [$tool] (${secs}s)" else "⚡ Claude reasoning (${secs}s)..."
                        TaskMonitorService.updateProgress(
                            getApplication(),
                            tool = tool.ifBlank { "Claude" },
                            step = step.ifBlank { "Processing..." },
                            elapsedSeconds = secs
                        )
                    }
                    "stdout" -> {
                        claudeOutput += event.text ?: ""
                        _avatarVisualState.value = AvatarVisualState.THINKING
                    }
                    "done" -> {
                        taskCompletedOrFailed = true
                        val res = event.result?.trim().orEmpty()
                        val exitCode = event.exit_code ?: 0
                        if (claudeOutput.isBlank()) {
                            claudeOutput = res.ifBlank {
                                if (exitCode != 0) "⚠️ Claude Code exited with code $exitCode without a text response."
                                else "Claude Code finished with no text output."
                            }
                        } else if (res.isNotBlank() && res != "Task completed." && res != "Task concluded." && res.length > claudeOutput.length) {
                            claudeOutput = res
                        }
                        val (allSteps, cleanResponse) = parseStepsAndCleanContent(claudeOutput, accumulatedSteps)
                        _avatarVisualState.value = AvatarVisualState.IDLE
                        _avatarLastSpoken.value = cleanResponse

                        val lang = voiceManager?.sttLanguage?.value ?: "en"
                        val spokenSummary = DevOpsVoiceSummarizer.summarizeOutcome(prompt, claudeOutput, event.result, language = lang)
                        voiceManager?.triggerSuccessFeedback()
                        fetchSystemProcesses()
                        TaskMonitorService.finishTask(getApplication(), summary = spokenSummary, isSuccess = true)
                    }
                    "error" -> {
                        taskCompletedOrFailed = true
                        val errMsg = "❌ " + (event.message ?: "Task error")
                        addAlert("Claude", event.message ?: "Task error")
                        claudeOutput = if (claudeOutput.isBlank()) errMsg else "$claudeOutput\n\n$errMsg"
                        _avatarVisualState.value = AvatarVisualState.IDLE
                        _avatarLastSpoken.value = errMsg

                        val lang = voiceManager?.sttLanguage?.value ?: "en"
                        val errSummary = if (lang == VoiceManager.STT_LANG_HEBREW || lang == "iw") "הרצת המשימה נעצרה עם שגיאה." else "Task stopped with an error."
                        voiceManager?.triggerErrorFeedback()
                        fetchSystemProcesses()
                        TaskMonitorService.finishTask(getApplication(), summary = event.message ?: errSummary, isSuccess = false)
                    }
                }

                val isStillExecuting = !taskCompletedOrFailed
                val (allSteps, cleanResponse) = parseStepsAndCleanContent(claudeOutput, accumulatedSteps)
                val updatedList = _messages.value.toMutableList()
                if (messageIndex < updatedList.size) {
                    updatedList[messageIndex] = DisplayMessage(
                        sender = "Claude",
                        content = cleanResponse,
                        isTerminal = false,
                        isExecuting = isStillExecuting,
                        activeStep = if (isStillExecuting) _thinkingStatus.value else null,
                        thinkingText = accumulatedThinking.ifBlank { null },
                        modelName = modelTag,
                        subagentSteps = allSteps
                    )
                    _messages.value = updatedList
                }
            }
        } catch (e: CancellationException) {
            taskCompletedOrFailed = true
            TaskMonitorService.cancelTask(getApplication())
            val cutText = if (claudeOutput.isNotBlank()) {
                "$claudeOutput\n\n🛑 [Command execution stopped by user]"
            } else {
                "🛑 [Command execution stopped by user]"
            }
            val (allSteps, cleanCutText) = parseStepsAndCleanContent(cutText, accumulatedSteps)
            val updatedList = _messages.value.toMutableList()
            if (messageIndex < updatedList.size) {
                updatedList[messageIndex] = DisplayMessage(
                    sender = "Claude",
                    content = cleanCutText,
                    isTerminal = false,
                    isExecuting = false,
                    activeStep = null,
                    thinkingText = accumulatedThinking.ifBlank { null },
                    modelName = modelTag,
                    subagentSteps = allSteps
                )
                _messages.value = updatedList
            }
            val stopNotice = "Command execution stopped by user."
            _avatarLastSpoken.value = stopNotice
        } catch (e: Exception) {
            taskCompletedOrFailed = true
            if (claudeOutput.contains("✓ Completed") || claudeOutput.contains("exit code")) {
                return
            }

            val isAbort = e.message?.contains("abort", ignoreCase = true) == true ||
                e.message?.contains("reset", ignoreCase = true) == true ||
                e.message?.contains("broken pipe", ignoreCase = true) == true
            val errorSummary = when {
                e.message?.contains("timeout", ignoreCase = true) == true ->
                    "Connection timeout reaching ${_hostIp.value}:8765. Verify Tailscale is active."
                isAbort ->
                    "Connection interrupted by mobile network or Tailscale."
                else ->
                    "Relay Error: ${e.message ?: "Connection error"}"
            }
            addAlert("Claude", errorSummary)
            TaskMonitorService.finishTask(getApplication(), summary = errorSummary, isSuccess = false)

            val finalMsg = if (claudeOutput.isNotBlank()) {
                "$claudeOutput\n\n⚠️ [Interrupted: $errorSummary]"
            } else {
                "⚠️ [Interrupted: $errorSummary]"
            }
            val (allSteps, cleanErrMsg) = parseStepsAndCleanContent(finalMsg, accumulatedSteps)
            val updatedList = _messages.value.toMutableList()
            if (messageIndex < updatedList.size) {
                updatedList[messageIndex] = DisplayMessage(
                    sender = "Claude",
                    content = cleanErrMsg,
                    isTerminal = false,
                    isExecuting = false,
                    activeStep = null,
                    thinkingText = accumulatedThinking.ifBlank { null },
                    modelName = modelTag,
                    subagentSteps = allSteps
                )
                _messages.value = updatedList
            }
            _avatarLastSpoken.value = "Connection interrupted: $errorSummary"
        } finally {
            // Anti-Hang Final Guarantee: Ensure message is NEVER left in isExecuting = true!
            if (!taskCompletedOrFailed && messageIndex < _messages.value.size) {
                taskCompletedOrFailed = true
                TaskMonitorService.finishTask(getApplication(), summary = "Task finished.", isSuccess = true)
                val updatedList = _messages.value.toMutableList()
                val currentMsg = updatedList[messageIndex]
                val (allSteps, cleanContent) = parseStepsAndCleanContent(currentMsg.content, currentMsg.subagentSteps)
                val finalContent = if (cleanContent.isNotBlank()) {
                    cleanContent
                } else if (accumulatedThinking.isNotBlank()) {
                    accumulatedThinking.trim().takeLast(600)
                } else {
                    "Task ended without a text response."
                }
                updatedList[messageIndex] = currentMsg.copy(
                    isExecuting = false,
                    activeStep = null,
                    content = finalContent,
                    subagentSteps = allSteps
                )
                _messages.value = updatedList
            }
        }
    }
}
