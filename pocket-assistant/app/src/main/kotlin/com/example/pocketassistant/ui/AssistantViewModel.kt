package com.example.pocketassistant.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.pocketassistant.data.ChatMessage
import com.example.pocketassistant.data.ClaudeRelayService
import com.example.pocketassistant.data.OllamaService
import com.example.pocketassistant.voice.VoiceManager
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

enum class AssistantMode {
    OLLAMA_CHAT,
    CLAUDE_CODE
}

enum class AvatarVisualState {
    IDLE,
    LISTENING,
    THINKING,
    SPEAKING
}

data class DisplayMessage(
    val sender: String,
    val content: String,
    val isTerminal: Boolean = false
)

class AssistantViewModel(
    private val ollamaService: OllamaService = OllamaService(),
    private val claudeService: ClaudeRelayService = ClaudeRelayService()
) : ViewModel() {

    // Default to the user's Tailscale IP
    private val _hostIp = MutableStateFlow("100.99.93.43")
    val hostIp: StateFlow<String> = _hostIp.asStateFlow()

    private val _mode = MutableStateFlow(AssistantMode.OLLAMA_CHAT)
    val mode: StateFlow<AssistantMode> = _mode.asStateFlow()

    private val _messages = MutableStateFlow<List<DisplayMessage>>(emptyList())
    val messages: StateFlow<List<DisplayMessage>> = _messages.asStateFlow()

    private val _isProcessing = MutableStateFlow(false)
    val isProcessing: StateFlow<Boolean> = _isProcessing.asStateFlow()

    private val _thinkingStatus = MutableStateFlow("")
    val thinkingStatus: StateFlow<String> = _thinkingStatus.asStateFlow()

    // Avatar state
    private val _avatarVisualState = MutableStateFlow(AvatarVisualState.IDLE)
    val avatarVisualState: StateFlow<AvatarVisualState> = _avatarVisualState.asStateFlow()

    private val _avatarLastSpoken = MutableStateFlow("Hello! Tap the orb or speak to ask anything or give me a coding task.")
    val avatarLastSpoken: StateFlow<String> = _avatarLastSpoken.asStateFlow()

    private val _activeAgentTag = MutableStateFlow("Ollama")
    val activeAgentTag: StateFlow<String> = _activeAgentTag.asStateFlow()

    private val chatHistory = mutableListOf<ChatMessage>()
    private var currentExecutionJob: Job? = null

    fun setHostIp(ip: String) {
        _hostIp.value = ip
    }

    fun setMode(newMode: AssistantMode) {
        _mode.value = newMode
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

    /**
     * Halts/pauses any ongoing generation and clears state so the user can send a new message.
     */
    fun cancelCurrentTask(voiceManager: VoiceManager? = null) {
        currentExecutionJob?.cancel()
        currentExecutionJob = null
        voiceManager?.stopSpeaking()
        _isProcessing.value = false
        _thinkingStatus.value = ""
        _avatarVisualState.value = AvatarVisualState.IDLE

        // Append cancellation notice to the active message if incomplete
        if (_messages.value.isNotEmpty()) {
            val last = _messages.value.last()
            if (last.sender != "You" && !last.content.endsWith(" [Cancelled]")) {
                val updated = _messages.value.toMutableList()
                updated[updated.lastIndex] = last.copy(content = last.content + " 🛑 [Cancelled by user]")
                _messages.value = updated
            }
        }
    }

    fun submitPrompt(prompt: String, voiceManager: VoiceManager? = null, isAvatarMode: Boolean = false) {
        if (prompt.isBlank()) return
        if (_isProcessing.value) {
            cancelCurrentTask(voiceManager)
        }

        val targetMode = if (isAvatarMode) {
            classifyIntent(prompt)
        } else if (prompt.trim().startsWith("Claude", ignoreCase = true)) {
            AssistantMode.CLAUDE_CODE
        } else {
            _mode.value
        }

        val agentLabel = if (targetMode == AssistantMode.CLAUDE_CODE) "Claude" else "Ollama"
        _activeAgentTag.value = agentLabel
        _messages.value = _messages.value + DisplayMessage("You", prompt)
        _isProcessing.value = true
        _thinkingStatus.value = if (targetMode == AssistantMode.CLAUDE_CODE) "⚡ Claude is executing command..." else "🧠 Ollama is thinking..."
        _avatarVisualState.value = AvatarVisualState.THINKING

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
            }
        }
    }

    private suspend fun executeOllamaChat(prompt: String, voiceManager: VoiceManager?) {
        chatHistory.add(ChatMessage(role = "user", content = prompt))
        val currentHistory = chatHistory.toList()

        var assistantReply = ""
        val assistantMessageIndex = _messages.value.size
        _messages.value = _messages.value + DisplayMessage("Ollama", "")

        try {
            ollamaService.streamChat(
                hostIp = _hostIp.value,
                history = currentHistory
            ).collect { token ->
                assistantReply += token
                _avatarVisualState.value = AvatarVisualState.SPEAKING
                _avatarLastSpoken.value = assistantReply
                voiceManager?.feedTokenToSpeech(token)

                val updatedList = _messages.value.toMutableList()
                if (assistantMessageIndex < updatedList.size) {
                    updatedList[assistantMessageIndex] = DisplayMessage("Ollama", assistantReply)
                    _messages.value = updatedList
                }
            }
            voiceManager?.flushRemainingSpeech()
            chatHistory.add(ChatMessage(role = "assistant", content = assistantReply))
        } catch (e: Exception) {
            val updatedList = _messages.value.toMutableList()
            val msg = if (e.message?.contains("timeout", ignoreCase = true) == true) {
                "⚠️ Timeout connecting to ${_hostIp.value}:8765\n• If using Tailscale: Toggle Tailscale ON.\n• If on same Wi-Fi: Tap Settings ⚙️ and use 10.218.75.9"
            } else {
                "Error: ${e.message}\nCheck host IP in Settings ⚙️"
            }
            updatedList[assistantMessageIndex] = DisplayMessage("Ollama", msg)
            _messages.value = updatedList
            _avatarLastSpoken.value = msg
        }
    }

    private suspend fun executeClaudeTask(prompt: String, voiceManager: VoiceManager? = null) {
        var terminalLogs = "⚡ Claude Code Starting...\n"
        val messageIndex = _messages.value.size
        _messages.value = _messages.value + DisplayMessage("Claude", terminalLogs, isTerminal = true)

        try {
            claudeService.streamClaudeTask(
                hostIp = _hostIp.value,
                prompt = prompt
            ).collect { event ->
                when (event.type) {
                    "start" -> terminalLogs += "Executing: ${event.command}\n"
                    "heartbeat" -> {
                        val secs = event.elapsed_seconds ?: 0
                        _thinkingStatus.value = "⚡ Claude reasoning with local LLM (${secs}s)..."
                    }
                    "stdout" -> {
                        terminalLogs += event.text ?: ""
                        _avatarVisualState.value = AvatarVisualState.SPEAKING
                        _avatarLastSpoken.value = event.text ?: terminalLogs
                    }
                    "done" -> {
                        terminalLogs += "\n✓ Completed with exit code ${event.exit_code}\n"
                        _avatarLastSpoken.value = "Task completed successfully."
                        voiceManager?.feedTokenToSpeech("Task completed with exit code ${event.exit_code}")
                    }
                    "error" -> {
                        terminalLogs += "\n✗ Error: ${event.message}\n"
                        _avatarLastSpoken.value = "Task failed: ${event.message}"
                    }
                }

                val updatedList = _messages.value.toMutableList()
                if (messageIndex < updatedList.size) {
                    updatedList[messageIndex] = DisplayMessage("Claude", terminalLogs, isTerminal = true)
                    _messages.value = updatedList
                }
            }
            voiceManager?.flushRemainingSpeech()
        } catch (e: Exception) {
            val updatedList = _messages.value.toMutableList()
            val isAbort = e.message?.contains("abort", ignoreCase = true) == true ||
                e.message?.contains("reset", ignoreCase = true) == true ||
                e.message?.contains("broken pipe", ignoreCase = true) == true
            val msg = when {
                e.message?.contains("timeout", ignoreCase = true) == true ->
                    "⚠️ Connection timeout reaching ${_hostIp.value}:8765\n• If using Tailscale: Toggle Tailscale ON.\n• If on same Wi-Fi: Tap Settings ⚙️ and use 10.218.75.9"
                isAbort ->
                    "⚠️ Connection dropped by mobile network/Tailscale.\n• Keep Tailscale active on phone.\n• Or use LAN IP 10.218.75.9 in Settings ⚙️ if on local Wi-Fi."
                else ->
                    "Relay Error: ${e.message}\nCheck host IP in Settings ⚙️"
            }
            updatedList[messageIndex] = DisplayMessage("Claude", msg, isTerminal = true)
            _messages.value = updatedList
            _avatarLastSpoken.value = msg
        }
    }
}
