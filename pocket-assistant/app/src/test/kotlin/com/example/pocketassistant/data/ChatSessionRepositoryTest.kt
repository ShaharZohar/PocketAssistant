package com.example.pocketassistant.data

import com.example.pocketassistant.ui.AssistantMode
import com.example.pocketassistant.ui.DisplayMessage
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import java.io.File
import java.util.UUID

class ChatSessionRepositoryTest {

    private lateinit var tempDir: File
    private lateinit var repository: ChatSessionRepository

    @Before
    fun setUp() {
        tempDir = File(System.getProperty("java.io.tmpdir"), "test_sessions_" + UUID.randomUUID())
        tempDir.mkdirs()
        repository = ChatSessionRepository(tempDir)
    }

    @After
    fun tearDown() {
        tempDir.deleteRecursively()
    }

    @Test
    fun testGenerateTitleFromPrompt() {
        // Short prompt
        val shortPrompt = "Explain Kotlin coroutines"
        assertEquals("Explain Kotlin coroutines", repository.generateTitleFromPrompt(shortPrompt))

        // Long prompt truncated at 36 chars
        val longPrompt = "Can you please build a full stack android application in Jetpack Compose?"
        val title = repository.generateTitleFromPrompt(longPrompt)
        assertTrue(title.endsWith("..."))
        assertTrue(title.length <= 36)

        // Multiline prompt: picks first non-empty line
        val multilinePrompt = "\n\n   What is Docker?   \nAnd how does it work?"
        assertEquals("What is Docker?", repository.generateTitleFromPrompt(multilinePrompt))

        // Blank prompt
        assertEquals("New Chat", repository.generateTitleFromPrompt("   \n\t  "))
    }

    @Test
    fun testSaveAndLoadSessions() = runTest {
        val session1 = ChatSession(
            title = "First Session",
            mode = AssistantMode.OLLAMA_CHAT,
            messages = listOf(
                DisplayMessage("You", "Hello"),
                DisplayMessage("Chat", "Hi there!")
            )
        )

        repository.saveOrUpdateSession(session1)
        val loaded = repository.loadSessions()

        assertEquals(1, loaded.size)
        assertEquals(session1.id, loaded[0].id)
        assertEquals("First Session", loaded[0].title)
        assertEquals(2, loaded[0].messages.size)
    }

    @Test
    fun testDeleteSession() = runTest {
        val session1 = ChatSession(title = "Session 1")
        val session2 = ChatSession(title = "Session 2")

        repository.saveOrUpdateSession(session1)
        repository.saveOrUpdateSession(session2)

        val beforeDelete = repository.loadSessions()
        assertEquals(2, beforeDelete.size)

        val remaining = repository.deleteSession(session1.id)
        assertEquals(1, remaining.size)
        assertEquals(session2.id, remaining[0].id)

        val reloaded = repository.loadSessions()
        assertEquals(1, reloaded.size)
        assertEquals(session2.id, reloaded[0].id)
    }

    @Test
    fun testRenameSession() = runTest {
        val session = ChatSession(title = "Initial Title")
        repository.saveOrUpdateSession(session)

        repository.renameSession(session.id, "Renamed Title")
        val updated = repository.getSessionById(session.id)

        assertNotNull(updated)
        assertEquals("Renamed Title", updated?.title)
    }

    @Test
    fun testClearSessionMessages() = runTest {
        val session = ChatSession(
            title = "Session With Messages",
            messages = listOf(
                DisplayMessage("You", "Question 1"),
                DisplayMessage("Chat", "Answer 1")
            ),
            chatHistory = listOf(
                ChatMessage("user", "Question 1"),
                ChatMessage("assistant", "Answer 1")
            )
        )
        repository.saveOrUpdateSession(session)

        val cleared = repository.clearSessionMessages(session.id)
        assertNotNull(cleared)
        assertEquals("Session With Messages", cleared?.title)
        assertTrue(cleared?.messages?.isEmpty() == true)
        assertTrue(cleared?.chatHistory?.isEmpty() == true)

        val reloaded = repository.getSessionById(session.id)
        assertTrue(reloaded?.messages?.isEmpty() == true)
    }

    @Test
    fun testClearAllSessions() = runTest {
        repository.saveOrUpdateSession(ChatSession(title = "Session A"))
        repository.saveOrUpdateSession(ChatSession(title = "Session B"))

        val before = repository.loadSessions()
        assertEquals(2, before.size)

        val cleared = repository.clearAllSessions()
        assertTrue(cleared.isEmpty())

        val after = repository.loadSessions()
        assertTrue(after.isEmpty())
    }
}

