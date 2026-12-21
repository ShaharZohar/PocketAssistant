package com.example.pocketassistant.data

import kotlinx.serialization.Serializable


interface EmbeddingService {
    suspend fun generateEmbedding(text: String): Result<FloatArray>
    suspend fun generateEmbeddings(texts: List<String>): Result<List<FloatArray>>
}

class RelayEmbeddingService(
    private val relayService: ClaudeRelayService,
    private val hostIp: String
) : EmbeddingService {


    override suspend fun generateEmbedding(text: String): Result<FloatArray> {
        return generateEmbeddings(listOf(text)).map { it.first() }
    }

    override suspend fun generateEmbeddings(texts: List<String>): Result<List<FloatArray>> {
        return relayService.fetchEmbeddings(
            hostIp = hostIp,
            texts = texts
        ).map { embeddingsList ->
            embeddingsList.map { it.toFloatArray() }
        }
    }
}
