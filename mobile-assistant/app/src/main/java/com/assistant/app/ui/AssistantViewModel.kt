package com.assistant.app.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.assistant.app.data.ChatMessage
import com.assistant.app.data.ClaudeRelayService
import com.assistant.app.data.OllamaService
import com.assistant.app.voice.VoiceManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

enum class AssistantMode {
    OLLAMA_CHAT,
    CLAUDE_CODE
}

data class DisplayMessage(
    val sender: String, // "You", "Ollama", "Claude"
    val content: String,
    val isTerminal: Boolean = false
)

class AssistantViewModel(
    private val ollamaService: OllamaService = OllamaService(),
    private val claudeService: ClaudeRelayService = ClaudeRelayService()
) : ViewModel() {

    private val _hostIp = MutableStateFlow("192.168.1.50")
    val hostIp: StateFlow<String> = _hostIp.asStateFlow()

    private val _mode = MutableStateFlow(AssistantMode.OLLAMA_CHAT)
    val mode: StateFlow<AssistantMode> = _mode.asStateFlow()

    private val _messages = MutableStateFlow<List<DisplayMessage>>(emptyList())
    val messages: StateFlow<List<DisplayMessage>> = _messages.asStateFlow()

    private val _isProcessing = MutableStateFlow(false)
    val isProcessing: StateFlow<Boolean> = _isProcessing.asStateFlow()

    private val chatHistory = mutableListOf<ChatMessage>()

    fun setHostIp(ip: String) {
        _hostIp.value = ip
    }

    fun setMode(newMode: AssistantMode) {
        _mode.value = newMode
    }

    fun submitPrompt(prompt: String, voiceManager: VoiceManager? = null) {
        if (prompt.isBlank() || _isProcessing.value) return

        // Auto-detect intent if user speaks "Claude, ..."
        val activeMode = if (prompt.trim().startsWith("Claude", ignoreCase = true)) {
            AssistantMode.CLAUDE_CODE
        } else {
            _mode.value
        }

        // Add user message
        _messages.value = _messages.value + DisplayMessage("You", prompt)
        _isProcessing.value = true

        viewModelScope.launch {
            if (activeMode == AssistantMode.OLLAMA_CHAT) {
                executeOllamaChat(prompt, voiceManager)
            } else {
                executeClaudeTask(prompt)
            }
            _isProcessing.value = false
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
                voiceManager?.feedTokenToSpeech(token)

                // Update live streaming message in list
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
            updatedList[assistantMessageIndex] = DisplayMessage("Ollama", "Error: ${e.message}\nCheck host IP & Ollama LAN binding.")
            _messages.value = updatedList
        }
    }

    private suspend fun executeClaudeTask(prompt: String) {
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
                    "stdout" -> terminalLogs += event.text ?: ""
                    "done" -> terminalLogs += "\n✓ Completed with exit code ${event.exit_code}\n"
                    "error" -> terminalLogs += "\n✗ Error: ${event.message}\n"
                }

                val updatedList = _messages.value.toMutableList()
                if (messageIndex < updatedList.size) {
                    updatedList[messageIndex] = DisplayMessage("Claude", terminalLogs, isTerminal = true)
                    _messages.value = updatedList
                }
            }
        } catch (e: Exception) {
            val updatedList = _messages.value.toMutableList()
            updatedList[messageIndex] = DisplayMessage("Claude", "Relay Error: ${e.message}\nIs scripts/claude_relay_server.py running?", isTerminal = true)
            _messages.value = updatedList
        }
    }
}

