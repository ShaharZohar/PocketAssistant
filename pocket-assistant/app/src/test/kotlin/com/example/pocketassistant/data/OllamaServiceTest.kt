package com.example.pocketassistant.data

import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.InetSocketAddress
import java.nio.charset.StandardCharsets

/**
 * Unit tests for OllamaService (drafted via local Ollama qwen2.5:7b, reviewed by Gemini).
 */
class OllamaServiceTest {

    private val service = OllamaService()

    @Test
    fun `fetchInstalledModels returns success with non-blank models`() = runTest {
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        val port = server.address.port
        val body = """{"models":[{"name":"qwen2.5:7b"},{"name":""},{"name":"   "},{"name":"gemma4:31b"}]}"""
            .toByteArray(StandardCharsets.UTF_8)

        server.createContext("/api/tags") { exchange ->
            exchange.responseHeaders.add("Content-Type", "application/json")
            exchange.sendResponseHeaders(200, body.size.toLong())
            exchange.responseBody.use { it.write(body) }
        }
        server.start()

        try {
            val result = service.fetchInstalledModels(hostIp = "127.0.0.1", port = port)
            assertTrue(result.isSuccess)
            assertEquals(listOf("qwen2.5:7b", "gemma4:31b"), result.getOrNull())
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun `fetchInstalledModels returns failure on invalid JSON`() = runTest {
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        val port = server.address.port
        val body = "not-valid-json".toByteArray(StandardCharsets.UTF_8)

        server.createContext("/api/tags") { exchange ->
            exchange.responseHeaders.add("Content-Type", "application/json")
            exchange.sendResponseHeaders(200, body.size.toLong())
            exchange.responseBody.use { it.write(body) }
        }
        server.start()

        try {
            val result = service.fetchInstalledModels(hostIp = "127.0.0.1", port = port)
            assertTrue(result.isFailure)
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun `streamChat emits tokens and ignores blank or invalid lines`() = runTest {
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        val port = server.address.port
        val ndjson = listOf(
            "",
            """{"message":{"role":"assistant","content":"Hello"},"done":false}""",
            "not-json-keepalive",
            """{"message":{"role":"assistant","content":" world"},"done":false}""",
            """{"message":{"role":"assistant","content":""},"done":true}""",
            """{"message":{"role":"assistant","content":"ignored after done"},"done":false}"""
        ).joinToString("\n").toByteArray(StandardCharsets.UTF_8)

        server.createContext("/api/chat") { exchange ->
            exchange.responseHeaders.add("Content-Type", "application/x-ndjson")
            exchange.sendResponseHeaders(200, ndjson.size.toLong())
            exchange.responseBody.use { it.write(ndjson) }
        }
        server.start()

        try {
            val tokens = service.streamChat(
                hostIp = "127.0.0.1",
                port = port,
                model = "qwen2.5:7b",
                history = listOf(ChatMessage(role = "user", content = "Hi"))
            ).toList()

            assertEquals(listOf("Hello", " world"), tokens)
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun `data classes preserve default values`() {
        val req = OllamaChatRequest(model = "qwen2.5:7b", messages = listOf(ChatMessage("user", "hi")))
        assertTrue(req.stream)

        val chunk = OllamaStreamChunk()
        assertEquals("", chunk.model)
        assertNull(chunk.message)
        assertFalse(chunk.done)

        val entry = OllamaModelEntry(name = "qwen2.5:7b")
        assertEquals("", entry.model)
        assertEquals("", entry.modified_at)
        assertEquals(0L, entry.size)

        val tags = OllamaTagsResponse()
        assertTrue(tags.models.isEmpty())
    }
}
