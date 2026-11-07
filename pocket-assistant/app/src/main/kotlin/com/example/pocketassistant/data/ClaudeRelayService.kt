package com.example.pocketassistant.data

import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.get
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
data class ClaudeHealthResponse(
    val status: String = "unknown",
    val claude_available: Boolean = false,
    val default_workspace: String? = null,
    val workspace_restricted: Boolean = true
)

@Serializable
data class ClaudeEventChunk(
    val type: String, // "start", "stdout", "thinking", "tool_use", "subagent", "done", "error", "heartbeat", "flow_step"
    val text: String? = null,
    val thinking: String? = null,
    val command: String? = null,
    val exit_code: Int? = null,
    val message: String? = null,
    val elapsed_seconds: Int? = null,
    val tool: String? = null,
    val tool_name: String? = null,
    val tool_input: String? = null,
    val subagent: String? = null,
    val result: String? = null,
    val step: String? = null,
    val agent: String? = null,
    val active_tool: String? = null,
    val active_step: String? = null
)

@Serializable
data class ProcessItem(
    val id: String,
    val name: String,
    val port: Int? = null,
    val status: String,
    val type: String,
    val icon: String? = null,
    val scope: String? = null
)

@Serializable
data class SkillItem(
    val id: String,
    val name: String,
    val status: String,
    val scope: String? = null
)

@Serializable
data class GraphNode(
    val id: String,
    val label: String,
    val type: String,
    val status: String
)

@Serializable
data class GraphLink(
    val source: String,
    val target: String,
    val active: Boolean
)

@Serializable
data class ActiveTaskInfo(
    val is_running: Boolean = false,
    val prompt: String = "",
    val active_tool: String = "",
    val active_step: String = "",
    val elapsed_seconds: Int = 0,
    val current_agent: String = ""
)

@Serializable
data class WorkspaceInfo(
    val path: String = "",
    val name: String = "",
    val restricted: Boolean = true,
    val permissions: String = ""
)

@Serializable
data class SystemProcessesResponse(
    val status: String = "unknown",
    val active_task: ActiveTaskInfo = ActiveTaskInfo(),
    val workspace: WorkspaceInfo = WorkspaceInfo(),
    val processes: List<ProcessItem> = emptyList(),
    val skills: List<SkillItem> = emptyList(),
    val nodes: List<GraphNode> = emptyList(),
    val links: List<GraphLink> = emptyList()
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
                connectTimeout(15, java.util.concurrent.TimeUnit.SECONDS)
                readTimeout(300, java.util.concurrent.TimeUnit.SECONDS)
                writeTimeout(60, java.util.concurrent.TimeUnit.SECONDS)
            }
        }
        install(ContentNegotiation) {
            json(jsonParser)
        }
        install(HttpTimeout) {
            connectTimeoutMillis = 15_000
            requestTimeoutMillis = 300_000 // 5 minutes for agentic coding tasks
            socketTimeoutMillis = 300_000
        }
    }

    /**
     * Checks health and Claude CLI availability on the Mac host relay daemon.
     */
    suspend fun checkHealth(hostIp: String, port: Int = 8765): Result<ClaudeHealthResponse> {
        return runCatching {
            val url = "http://$hostIp:$port/health"
            val response: String = client.get(url).body()
            jsonParser.decodeFromString<ClaudeHealthResponse>(response)
        }
    }

    /**
     * Fetches live running processes, agent state, skills, and graph topology from host.
     */
    suspend fun fetchSystemProcesses(hostIp: String, port: Int = 8765): Result<SystemProcessesResponse> {
        return runCatching {
            val url = "http://$hostIp:$port/api/processes"
            val response: String = client.get(url).body()
            jsonParser.decodeFromString<SystemProcessesResponse>(response)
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
                val rawLine = runCatching { channel.readUTF8Line() }.getOrNull() ?: break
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
