package com.example.pocketassistant.data

import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.preparePost
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.contentType
import io.ktor.serialization.kotlinx.json.json
import io.ktor.utils.io.ByteReadChannel
import io.ktor.utils.io.readUTF8Line
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
data class ClaudeTaskRequest(
    val prompt: String,
    val workspace: String? = null
)

@Serializable
data class ClaudeEventChunk(
    val type: String, // "start", "stdout", "done", "error", "heartbeat"
    val text: String? = null,
    val command: String? = null,
    val exit_code: Int? = null,
    val message: String? = null,
    val elapsed_seconds: Int? = null
)

class ClaudeRelayService {

    private val jsonParser = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    private val client = HttpClient(OkHttp) {
        engine {
            config {
                retryOnConnectionFailure(true)
            }
        }
        install(ContentNegotiation) {
            json(jsonParser)
        }
        install(HttpTimeout) {
            connectTimeoutMillis = 30_000
            requestTimeoutMillis = 300_000 // 5 minutes for agentic coding tasks
            socketTimeoutMillis = 300_000
        }
    }

    /**
     * Executes an agentic coding task on the Mac host via Claude Code and streams terminal output in real-time.
     */
    fun streamClaudeTask(
        hostIp: String,
        port: Int = 8765,
        prompt: String,
        workspace: String? = null
    ): Flow<ClaudeEventChunk> = flow {
        val url = "http://$hostIp:$port/api/claude"
        val request = ClaudeTaskRequest(prompt = prompt, workspace = workspace)

        client.preparePost(url) {
            contentType(ContentType.Application.Json)
            setBody(request)
        }.execute { response ->
            val channel: ByteReadChannel = response.body()
            while (!channel.isClosedForRead) {
                val rawLine = channel.readUTF8Line() ?: break
                if (rawLine.startsWith("data: ")) {
                    val jsonPayload = rawLine.removePrefix("data: ").trim()
                    try {
                        val event = jsonParser.decodeFromString<ClaudeEventChunk>(jsonPayload)
                        emit(event)
                        if (event.type == "done" || event.type == "error") {
                            break
                        }
                    } catch (e: Exception) {
                        // Keep parsing subsequent events
                    }
                }
            }
        }
    }
}

