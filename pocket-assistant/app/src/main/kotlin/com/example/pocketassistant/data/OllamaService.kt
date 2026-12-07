package com.example.pocketassistant.data

import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.preparePost
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.contentType
import io.ktor.serialization.kotlinx.json.json
import io.ktor.utils.io.ByteReadChannel
import io.ktor.utils.io.readUTF8Line
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
data class ChatMessage(
    val role: String,
    val content: String
)

@Serializable
data class OllamaChatRequest(
    val model: String,
    val messages: List<ChatMessage>,
    val stream: Boolean = true
)

@Serializable
data class OllamaStreamChunk(
    val model: String = "",
    val message: ChatMessage? = null,
    val done: Boolean = false
)

@Serializable
data class OllamaModelEntry(
    val name: String,
    val model: String = "",
    val modified_at: String = "",
    val size: Long = 0L
)

@Serializable
data class OllamaTagsResponse(
    val models: List<OllamaModelEntry> = emptyList()
)

class OllamaService {

    @Volatile
    var authToken: String = ""

    private fun HttpRequestBuilder.applyAuth(token: String = authToken) {
        val trimmed = token.trim()
        if (trimmed.isNotEmpty()) {
            header(HttpHeaders.Authorization, "Bearer $trimmed")
        }
    }

    private val jsonParser = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    private val client = HttpClient(OkHttp) {
        install(ContentNegotiation) {
            json(jsonParser)
        }
        install(HttpTimeout) {
            connectTimeoutMillis = 15_000
            requestTimeoutMillis = 120_000
            socketTimeoutMillis = 120_000
        }
    }

    /**
     * Fetches installed models from Ollama daemon via /api/tags
     */
    suspend fun fetchInstalledModels(hostIp: String, port: Int = 8765): Result<List<String>> {
        return runCatching {
            val url = "http://$hostIp:$port/api/tags"
            val response: String = client.get(url) { applyAuth() }.body()
            val parsed = jsonParser.decodeFromString<OllamaTagsResponse>(response)
            parsed.models.map { it.name }.filter { it.isNotBlank() }
        }
    }

    /**
     * Streams token chunks in real-time from Ollama running on your Mac host over Tailscale.
     */
    fun streamChat(
        hostIp: String,
        port: Int = 8765,
        model: String = "gemma4:31b",
        history: List<ChatMessage>
    ): Flow<String> = flow {
        val url = "http://$hostIp:$port/api/chat"
        val requestBody = OllamaChatRequest(
            model = model,
            messages = history,
            stream = true
        )

        client.preparePost(url) {
            applyAuth()
            contentType(ContentType.Application.Json)
            setBody(requestBody)
        }.execute { response ->
            val channel: ByteReadChannel = response.body()
            while (!channel.isClosedForRead) {
                val line = channel.readUTF8Line() ?: break
                if (line.isBlank()) continue

                try {
                    val chunk = jsonParser.decodeFromString<OllamaStreamChunk>(line)
                    val token = chunk.message?.content
                    if (!token.isNullOrEmpty()) {
                        emit(token)
                    }
                    if (chunk.done) break
                } catch (e: Exception) {
                    // Ignore non-json boundary lines or keep-alives
                }
            }
        }
    }
}

