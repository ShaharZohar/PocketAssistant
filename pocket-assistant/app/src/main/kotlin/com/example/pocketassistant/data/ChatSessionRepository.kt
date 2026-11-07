package com.example.pocketassistant.data

import android.content.Context
import com.example.pocketassistant.ui.AssistantMode
import com.example.pocketassistant.ui.DisplayMessage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.util.UUID

@Serializable
data class ChatSession(
    val id: String = UUID.randomUUID().toString(),
    val title: String = "New Chat",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val mode: AssistantMode = AssistantMode.OLLAMA_CHAT,
    val messages: List<DisplayMessage> = emptyList(),
    val chatHistory: List<ChatMessage> = emptyList()
)

class ChatSessionRepository(private val baseDir: File) {
    constructor(context: Context) : this(context.filesDir)

    private val mutex = Mutex()
    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = true
        encodeDefaults = true
    }
    private val file = File(baseDir, "chat_sessions.json")

    private fun readFromFileLocked(): List<ChatSession> {
        if (!file.exists()) return emptyList()
        return try {
            val content = file.readText()
            if (content.isBlank()) emptyList()
            else json.decodeFromString<List<ChatSession>>(content).sortedByDescending { it.updatedAt }
        } catch (e: Exception) {
            emptyList()
        }
    }

    private fun writeToFileLocked(sessions: List<ChatSession>) {
        try {
            val sorted = sessions.sortedByDescending { it.updatedAt }
            val tempFile = File(baseDir, "chat_sessions_temp.json")
            tempFile.writeText(json.encodeToString(sorted))
            if (!tempFile.renameTo(file)) {
                file.writeText(json.encodeToString(sorted))
                tempFile.delete()
            }
        } catch (e: Exception) {
            try {
                file.writeText(json.encodeToString(sessions))
            } catch (_: Exception) {}
        }
    }

    suspend fun loadSessions(): List<ChatSession> = withContext(Dispatchers.IO) {
        mutex.withLock { readFromFileLocked() }
    }

    suspend fun getSessionById(sessionId: String): ChatSession? = withContext(Dispatchers.IO) {
        mutex.withLock { readFromFileLocked().find { it.id == sessionId } }
    }

    suspend fun saveOrUpdateSession(session: ChatSession): List<ChatSession> = withContext(Dispatchers.IO) {
        mutex.withLock {
            val sessions = readFromFileLocked()
            val existing = sessions.find { it.id == session.id }
            val updated = if (existing != null) {
                sessions.map { if (it.id == session.id) session.copy(updatedAt = System.currentTimeMillis()) else it }
            } else {
                listOf(session.copy(updatedAt = System.currentTimeMillis())) + sessions
            }
            writeToFileLocked(updated)
            readFromFileLocked()
        }
    }

    suspend fun deleteSession(sessionId: String): List<ChatSession> = withContext(Dispatchers.IO) {
        mutex.withLock {
            val sessions = readFromFileLocked()
            val remaining = sessions.filter { it.id != sessionId }
            writeToFileLocked(remaining)
            readFromFileLocked()
        }
    }

    suspend fun renameSession(sessionId: String, newTitle: String): List<ChatSession> = withContext(Dispatchers.IO) {
        mutex.withLock {
            val sessions = readFromFileLocked()
            val updated = sessions.map {
                if (it.id == sessionId) it.copy(title = newTitle.trim(), updatedAt = System.currentTimeMillis()) else it
            }
            writeToFileLocked(updated)
            readFromFileLocked()
        }
    }

    suspend fun clearSessionMessages(sessionId: String): ChatSession? = withContext(Dispatchers.IO) {
        mutex.withLock {
            val sessions = readFromFileLocked()
            var targetSession: ChatSession? = null
            val updated = sessions.map {
                if (it.id == sessionId) {
                    val cleared = it.copy(
                        messages = emptyList(),
                        chatHistory = emptyList(),
                        updatedAt = System.currentTimeMillis()
                    )
                    targetSession = cleared
                    cleared
                } else it
            }
            writeToFileLocked(updated)
            targetSession
        }
    }

    suspend fun clearAllSessions(): List<ChatSession> = withContext(Dispatchers.IO) {
        mutex.withLock {
            writeToFileLocked(emptyList())
            emptyList()
        }
    }

    fun generateTitleFromPrompt(prompt: String): String {
        val clean = prompt.lineSequence().firstOrNull { it.isNotBlank() }?.trim() ?: return "New Chat"
        return if (clean.length > 36) {
            clean.take(33).trimEnd() + "..."
        } else {
            clean
        }
    }
}
