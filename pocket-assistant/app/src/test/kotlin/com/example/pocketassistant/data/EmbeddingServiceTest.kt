package com.example.pocketassistant.data

import org.junit.Assert.*
import org.junit.Test
import kotlinx.coroutines.runBlocking

class EmbeddingServiceTest {

    class FakeClaudeRelayService : ClaudeRelayService() {
        var shouldSucceed = true
        var mockEmbeddings = listOf(
            listOf(0.1f, 0.2f, 0.3f),
            listOf(0.4f, 0.5f, 0.6f)
        )

        override suspend fun fetchEmbeddings(
            hostIp: String,
            texts: List<String>,
            model: String?,
            port: Int
        ): Result<List<List<Float>>> {
            return if (shouldSucceed) {
                Result.success(mockEmbeddings)
            } else {
                Result.failure(Exception("Network error"))
            }
        }
    }

    @Test
    fun testGenerateEmbeddingSuccess() = runBlocking {
        val fakeRelay = FakeClaudeRelayService()
        val service = RelayEmbeddingService(fakeRelay, "127.0.0.1")

        val result = service.generateEmbedding("hello")

        assertTrue(result.isSuccess)
        val embedding = result.getOrThrow()
        assertArrayEquals(floatArrayOf(0.1f, 0.2f, 0.3f), embedding, 0.0001f)
    }

    @Test
    fun testGenerateEmbeddingsSuccess() = runBlocking {
        val fakeRelay = FakeClaudeRelayService()
        val service = RelayEmbeddingService(fakeRelay, "127.0.0.1")

        val result = service.generateEmbeddings(listOf("hello", "world"))

        assertTrue(result.isSuccess)
        val embeddings = result.getOrThrow()
        assertEquals(2, embeddings.size)
        assertArrayEquals(floatArrayOf(0.1f, 0.2f, 0.3f), embeddings[0], 0.0001f)
        assertArrayEquals(floatArrayOf(0.4f, 0.5f, 0.6f), embeddings[1], 0.0001f)
    }

    @Test
    fun testGenerateEmbeddingFailure() = runBlocking {
        val fakeRelay = FakeClaudeRelayService().apply { shouldSucceed = false }
        val service = RelayEmbeddingService(fakeRelay, "127.0.0.1")

        val result = service.generateEmbedding("hello")

        assertTrue(result.isFailure)
        assertEquals("Network error", result.exceptionOrNull()?.message)
    }

    @Test
    fun testGenerateEmbeddingsFailure() = runBlocking {
        val fakeRelay = FakeClaudeRelayService().apply { shouldSucceed = false }
        val service = RelayEmbeddingService(fakeRelay, "127.0.0.1")

        val result = service.generateEmbeddings(listOf("hello", "world"))

        assertTrue(result.isFailure)
        assertEquals("Network error", result.exceptionOrNull()?.message)
    }
}
