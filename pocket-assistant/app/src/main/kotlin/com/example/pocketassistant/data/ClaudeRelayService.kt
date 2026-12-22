package com.example.pocketassistant.data

import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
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
data class ClaudeTaskRequest(
    val prompt: String,
    val workspace: String? = null,
    val model: String? = null,
    val permission_mode: String? = null,
    val dangerously_skip_permissions: Boolean = true,
    val max_thinking_tokens: Int? = null,
    val continue_session: Boolean = false,
    val resume_session_id: String? = null,
    val append_system_prompt: String? = null,
    val timeout_seconds: Int? = null,
    val session_id: String? = null,
    val open_terminal: Boolean = true
)

@Serializable
data class ClaudeOptionItem(
    val id: String,
    val short_id: String? = null,
    val name: String,
    val desc: String? = null
)

@Serializable
data class ThinkingPresetItem(
    val tokens: Int,
    val label: String
)

@Serializable
data class RolePresetItem(
    val id: String,
    val name: String,
    val prompt: String
)

@Serializable
data class QuickActionItem(
    val id: String,
    val label: String,
    val prompt: String
)

@Serializable
data class WorkspaceOptionItem(
    val id: String,
    val name: String,
    val subpath: String = ""
)

@Serializable
data class ClaudeOptionsResponse(
    val status: String = "unknown",
    val models: List<ClaudeOptionItem> = emptyList(),
    val permission_modes: List<ClaudeOptionItem> = emptyList(),
    val thinking_presets: List<ThinkingPresetItem> = emptyList(),
    val role_presets: List<RolePresetItem> = emptyList(),
    val quick_actions: List<QuickActionItem> = emptyList(),
    val workspaces: List<WorkspaceOptionItem> = emptyList()
)

data class ClaudeControllerConfig(
    val model: String = "claude-3-7-sonnet-20250219",
    val modelShortName: String = "3.7 Sonnet",
    val permissionMode: String = "bypassPermissions", // "bypassPermissions", "acceptNonDestructive", "planOnly"
    val dangerouslySkipPermissions: Boolean = true,
    val thinkingTokens: Int = 2048,
    val continueSession: Boolean = false,
    val resumeSessionId: String? = null,
    val rolePresetId: String = "clean_cli",
    val rolePresetName: String = "Clean CLI (Scratch)",
    val customSystemPrompt: String = "",
    val targetWorkspaceSubpath: String = "",
    val openTerminalWindow: Boolean = true
) {
    val displayPermissionMode: String
        get() = when (permissionMode) {
            "bypassPermissions" -> "Autonomous"
            "acceptNonDestructive" -> "Safe Read"
            "planOnly" -> "Plan Only"
            else -> permissionMode
        }

    val displayThinking: String
        get() = when (thinkingTokens) {
            0 -> "Off"
            2048 -> "2K"
            8000 -> "8K"
            16000 -> "16K"
            32000 -> "32K"
            else -> "${thinkingTokens / 1024}K"
        }

    val displayScope: String
        get() = when (targetWorkspaceSubpath) {
            "pocket-assistant" -> "pocket-assistant"
            "scripts" -> "scripts"
            else -> "hybrid-workspace"
        }
}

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
data class SystemMetrics(
    val cpu_usage: Float = 0f,
    val ram_usage: Float = 0f,
    val ram_total_gb: Float = 0f,
    val ram_used_gb: Float = 0f,
    val vram_usage: Float = 0f,
    val vram_total_gb: Float = 0f,
    val vram_used_gb: Float = 0f,
    val uptime_seconds: Long = 0
)

@Serializable
data class SystemProcessesResponse(
    val status: String = "unknown",
    val metrics: SystemMetrics? = null,
    val active_task: ActiveTaskInfo = ActiveTaskInfo(),
    val workspace: WorkspaceInfo = WorkspaceInfo(),
    val processes: List<ProcessItem> = emptyList(),
    val skills: List<SkillItem> = emptyList(),
    val nodes: List<GraphNode> = emptyList(),
    val links: List<GraphLink> = emptyList()
)

@Serializable
data class ClaudeSlashCommand(
    val command: String,
    val label: String = "",
    val description: String = "",
    val category: String = "command"
)

@Serializable
data class ClaudeCommandsResponse(
    val commands: List<ClaudeSlashCommand> = emptyList()
)

@Serializable
data class ApprovalRequest(
    val request_id: String,
    val action: String,
    val details: String = "",
    val session_id: String = "",
    val status: String = "pending",
    val created_at: Double = 0.0,
    val resolved_at: Double? = null,
    val reason: String = ""
)

@Serializable
data class PendingApprovalsResponse(
    val pending: List<ApprovalRequest> = emptyList()
)

@Serializable
data class ApprovalDecisionRequest(
    val approved: Boolean,
    val reason: String = ""
)

@Serializable
data class ApprovalDecisionResponse(
    val status: String = "",
    val request: ApprovalRequest? = null
)

@Serializable
data class WorkspaceFileContentResponse(
    val path: String = "",
    val relative_path: String = "",
    val content: String = "",
    val size_bytes: Int = 0,
    val line_count: Int = 0,
    val truncated: Boolean = false,
    val error: String? = null
)

open class ClaudeRelayService {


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
        engine {
            config {
                retryOnConnectionFailure(true)
                connectTimeout(15, java.util.concurrent.TimeUnit.SECONDS)
                readTimeout(600, java.util.concurrent.TimeUnit.SECONDS)
                writeTimeout(60, java.util.concurrent.TimeUnit.SECONDS)
            }
        }
        install(ContentNegotiation) {
            json(jsonParser)
        }
        install(HttpTimeout) {
            connectTimeoutMillis = 15_000
            requestTimeoutMillis = 600_000 // 10 minutes for agentic coding tasks
            socketTimeoutMillis = 600_000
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
            val response: String = client.get(url) { applyAuth() }.body()
            jsonParser.decodeFromString<SystemProcessesResponse>(response)
        }
    }

    /**
     * Fetches available Claude Code CLI slash commands, skills, and agents from host.
     */
    suspend fun fetchClaudeCommands(hostIp: String, port: Int = 8765): Result<List<ClaudeSlashCommand>> {
        return runCatching {
            val url = "http://$hostIp:$port/api/claude/commands"
            val response: String = client.get(url) { applyAuth() }.body()
            jsonParser.decodeFromString<ClaudeCommandsResponse>(response).commands
        }
    }

    /**
     * Fetches currently pending interactive approval requests from the host relay server.
     */
    suspend fun fetchPendingApprovals(hostIp: String, port: Int = 8765): Result<List<ApprovalRequest>> {
        return runCatching {
            val url = "http://$hostIp:$port/api/approvals/pending"
            val response: String = client.get(url) { applyAuth() }.body()
            jsonParser.decodeFromString<PendingApprovalsResponse>(response).pending
        }
    }

    /**
     * Submits an Approve or Decline decision for a pending approval request.
     */
    suspend fun respondToApproval(
        hostIp: String,
        requestId: String,
        approved: Boolean,
        reason: String = "",
        port: Int = 8765
    ): Result<ApprovalDecisionResponse> {
        return runCatching {
            val url = "http://$hostIp:$port/api/approvals/respond/$requestId"
            val response: String = client.post(url) {
                applyAuth()
                contentType(ContentType.Application.Json)
                setBody(ApprovalDecisionRequest(approved = approved, reason = reason))
            }.body()
            jsonParser.decodeFromString<ApprovalDecisionResponse>(response)
        }
    }

    /**
     * Reads a UTF-8 text file inside the host workspace (read-only).
     */
    open suspend fun readWorkspaceFile(
        hostIp: String,
        path: String,
        port: Int = 8765
    ): Result<WorkspaceFileContentResponse> {
        return runCatching {
            val encodedPath = java.net.URLEncoder.encode(path, "UTF-8")
            val url = "http://$hostIp:$port/api/files/read?path=$encodedPath"
            val response: String = client.get(url) { applyAuth() }.body()
            val parsed = jsonParser.decodeFromString<WorkspaceFileContentResponse>(response)
            if (!parsed.error.isNullOrBlank()) {
                throw IllegalStateException(parsed.error)
            }
            parsed
        }
    }

    /**
     * Fetches available CLI options and presets for Claude Code controller.
     */
    suspend fun fetchClaudeOptions(hostIp: String, port: Int = 8765): Result<ClaudeOptionsResponse> {
        return runCatching {
            val url = "http://$hostIp:$port/api/claude/options"
            val response: String = client.get(url) { applyAuth() }.body()
            jsonParser.decodeFromString<ClaudeOptionsResponse>(response)
        }
    }

    /**
     * Fetches embeddings for a list of texts from the host relay server.
     */
    open suspend fun fetchEmbeddings(
        hostIp: String,
        texts: List<String>,
        model: String? = null,
        port: Int = 8765
    ): Result<List<List<Float>>> {
        return runCatching {
            val url = "http://$hostIp:$port/api/embeddings"
            val response: String = client.post(url) {
                applyAuth()
                contentType(ContentType.Application.Json)
                setBody(mapOf("texts" to texts, "model" to model))
            }.body()
            // Assuming the response is a JSON list of lists
            jsonParser.decodeFromString<List<List<Float>>>(response)
        }
    }

    /**
     * Closes the active session on the host, wiping scratch files and closing the laptop terminal.

     */
    suspend fun closeSession(
        hostIp: String,
        port: Int = 8765,
        sessionId: String? = null,
        clearAll: Boolean = false
    ): Result<Unit> = runCatching {
        val url = "http://$hostIp:$port/api/claude/session/close"
        val sessionField = if (sessionId != null) "\"$sessionId\"" else "null"
        val bodyPayload = """{"session_id":$sessionField,"all":$clearAll}"""
        client.preparePost(url) {
            applyAuth()
            contentType(ContentType.Application.Json)
            setBody(bodyPayload)
        }.execute { /* consume */ }
        Unit
    }

    /**
     * Executes an agentic coding task on the Mac host via Claude Code and streams terminal output in real-time.
     */
    fun streamClaudeTask(
        hostIp: String,
        port: Int = 8765,
        prompt: String,
        workspace: String? = null,
        model: String? = null,
        permissionMode: String? = null,
        dangerouslySkipPermissions: Boolean = true,
        maxThinkingTokens: Int? = null,
        continueSession: Boolean = false,
        resumeSessionId: String? = null,
        appendSystemPrompt: String? = null,
        timeoutSeconds: Int? = null,
        sessionId: String? = null,
        openTerminal: Boolean = true
    ): Flow<ClaudeEventChunk> = flow {
        val url = "http://$hostIp:$port/api/claude"
        val request = ClaudeTaskRequest(
            prompt = prompt,
            workspace = workspace,
            model = model,
            permission_mode = permissionMode,
            dangerously_skip_permissions = dangerouslySkipPermissions,
            max_thinking_tokens = maxThinkingTokens,
            continue_session = continueSession,
            resume_session_id = resumeSessionId,
            append_system_prompt = appendSystemPrompt,
            timeout_seconds = timeoutSeconds,
            session_id = sessionId,
            open_terminal = openTerminal
        )

        client.preparePost(url) {
            applyAuth()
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
