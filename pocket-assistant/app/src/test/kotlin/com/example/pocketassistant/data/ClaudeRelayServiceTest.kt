package com.example.pocketassistant.data

import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test

class ClaudeRelayServiceTest {

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    @Test
    fun testStartEventChunkDeserialization() {
        val raw = """
            {
                "type": "start",
                "command": "/Users/shahar/.local/bin/claude -p hello",
                "workspace": "/Users/shahar/workspace",
                "sandbox": "hybrid-workspace only"
            }
        """.trimIndent()

        val event = json.decodeFromString<ClaudeEventChunk>(raw)
        assertEquals("start", event.type)
        assertEquals("/Users/shahar/.local/bin/claude -p hello", event.command)
        assertNull(event.exit_code)
    }

    @Test
    fun testThinkingEventChunkDeserialization() {
        val raw = """
            {
                "type": "thinking",
                "thinking": "Analyzing project structure and requirements...",
                "text": "Analyzing project structure and requirements..."
            }
        """.trimIndent()

        val event = json.decodeFromString<ClaudeEventChunk>(raw)
        assertEquals("thinking", event.type)
        assertEquals("Analyzing project structure and requirements...", event.thinking)
        assertEquals("Analyzing project structure and requirements...", event.text)
    }

    @Test
    fun testToolUseEventChunkDeserialization() {
        val raw = """
            {
                "type": "tool_use",
                "tool": "Bash",
                "tool_name": "Bash",
                "tool_input": "{\"command\": \"git status\"}"
            }
        """.trimIndent()

        val event = json.decodeFromString<ClaudeEventChunk>(raw)
        assertEquals("tool_use", event.type)
        assertEquals("Bash", event.tool)
        assertEquals("Bash", event.tool_name)
        assertTrue(event.tool_input?.contains("git status") == true)
    }

    @Test
    fun testSubagentEventChunkDeserialization() {
        val raw = """
            {
                "type": "subagent",
                "subagent": "Subagent (a2a97e8c)",
                "step": "Scanning workspace diff"
            }
        """.trimIndent()

        val event = json.decodeFromString<ClaudeEventChunk>(raw)
        assertEquals("subagent", event.type)
        assertEquals("Subagent (a2a97e8c)", event.subagent)
        assertEquals("Scanning workspace diff", event.step)
    }

    @Test
    fun testFlowStepAndHeartbeatEventChunkDeserialization() {
        val flowRaw = """
            {
                "type": "flow_step",
                "tool": "File Reader",
                "step": "Reading MainActivity.kt",
                "agent": "Claude Code"
            }
        """.trimIndent()
        val flowEvt = json.decodeFromString<ClaudeEventChunk>(flowRaw)
        assertEquals("flow_step", flowEvt.type)
        assertEquals("File Reader", flowEvt.tool)
        assertEquals("Reading MainActivity.kt", flowEvt.step)

        val hbRaw = """
            {
                "type": "heartbeat",
                "elapsed_seconds": 12,
                "active_tool": "LiteLLM Router",
                "active_step": "LLM Inference & Tool Invocation"
            }
        """.trimIndent()
        val hbEvt = json.decodeFromString<ClaudeEventChunk>(hbRaw)
        assertEquals("heartbeat", hbEvt.type)
        assertEquals(12, hbEvt.elapsed_seconds)
        assertEquals("LiteLLM Router", hbEvt.active_tool)
        assertEquals("LLM Inference & Tool Invocation", hbEvt.active_step)
    }

    @Test
    fun testDoneAndErrorEventChunkDeserialization() {
        val doneRaw = """
            {
                "type": "done",
                "exit_code": 0,
                "result": "All tasks completed successfully."
            }
        """.trimIndent()
        val doneEvt = json.decodeFromString<ClaudeEventChunk>(doneRaw)
        assertEquals("done", doneEvt.type)
        assertEquals(0, doneEvt.exit_code)
        assertEquals("All tasks completed successfully.", doneEvt.result)

        val errRaw = """
            {
                "type": "error",
                "message": "Process timed out after 300s."
            }
        """.trimIndent()
        val errEvt = json.decodeFromString<ClaudeEventChunk>(errRaw)
        assertEquals("error", errEvt.type)
        assertEquals("Process timed out after 300s.", errEvt.message)
    }

    @Test
    fun testSystemProcessesResponseDeserialization() {
        val raw = """
            {
                "status": "online",
                "active_task": {
                    "is_running": true,
                    "prompt": "Build unit tests",
                    "active_tool": "Claude Code",
                    "active_step": "Generating tests",
                    "elapsed_seconds": 5,
                    "current_agent": "Claude Code Agent"
                },
                "workspace": {
                    "path": "/hybrid-workspace",
                    "name": "hybrid-workspace",
                    "restricted": true,
                    "permissions": "Sandboxed"
                },
                "processes": [
                    { "id": "p1", "name": "LiteLLM", "port": 4000, "status": "active", "type": "backend" }
                ],
                "skills": [
                    { "id": "s1", "name": "code-review", "status": "enabled" }
                ],
                "nodes": [
                    { "id": "n1", "label": "Client", "type": "client", "status": "online" }
                ],
                "links": [
                    { "source": "n1", "target": "p1", "active": true }
                ]
            }
        """.trimIndent()

        val resp = json.decodeFromString<SystemProcessesResponse>(raw)
        assertEquals("online", resp.status)
        assertTrue(resp.active_task.is_running)
        assertEquals("Build unit tests", resp.active_task.prompt)
        assertEquals(1, resp.processes.size)
        assertEquals("LiteLLM", resp.processes[0].name)
        assertEquals(1, resp.skills.size)
        assertEquals(1, resp.nodes.size)
        assertEquals(1, resp.links.size)
    }

    @Test
    fun testClaudeHealthResponseDeserialization() {
        val raw = """
            {
                "status": "online",
                "claude_available": true,
                "default_workspace": "/Users/shahar/workspace",
                "workspace_restricted": true
            }
        """.trimIndent()

        val health = json.decodeFromString<ClaudeHealthResponse>(raw)
        assertEquals("online", health.status)
        assertTrue(health.claude_available)
        assertEquals("/Users/shahar/workspace", health.default_workspace)
        assertTrue(health.workspace_restricted)
    }

    @Test
    fun testClaudeTaskRequestWithControllerOptions() {
        val request = ClaudeTaskRequest(
            prompt = "Run Android unit tests",
            workspace = "pocket-assistant",
            model = "claude-3-7-sonnet-20250219",
            permission_mode = "bypassPermissions",
            dangerously_skip_permissions = true,
            max_thinking_tokens = 8000,
            continue_session = true,
            resume_session_id = "sess_001",
            append_system_prompt = "Act as Senior QA Engineer.",
            timeout_seconds = 600,
            session_id = "test_sess_001",
            open_terminal = true
        )

        val serialized = json.encodeToString(ClaudeTaskRequest.serializer(), request)
        val deserialized = json.decodeFromString<ClaudeTaskRequest>(serialized)

        assertEquals("Run Android unit tests", deserialized.prompt)
        assertEquals("pocket-assistant", deserialized.workspace)
        assertEquals("claude-3-7-sonnet-20250219", deserialized.model)
        assertEquals("bypassPermissions", deserialized.permission_mode)
        assertTrue(deserialized.dangerously_skip_permissions)
        assertEquals(8000, deserialized.max_thinking_tokens)
        assertTrue(deserialized.continue_session)
        assertEquals("sess_001", deserialized.resume_session_id)
        assertEquals("Act as Senior QA Engineer.", deserialized.append_system_prompt)
        assertEquals(600, deserialized.timeout_seconds)
        assertEquals("test_sess_001", deserialized.session_id)
        assertTrue(deserialized.open_terminal)
    }

    @Test
    fun testClaudeOptionsResponseDeserialization() {
        val raw = """
            {
                "status": "ok",
                "models": [
                    {"id": "claude-3-7-sonnet-20250219", "short_id": "claude-3-7-sonnet", "name": "Claude 3.7 Sonnet"}
                ],
                "permission_modes": [
                    {"id": "bypassPermissions", "name": "Full Autonomous"}
                ],
                "thinking_presets": [
                    {"tokens": 2048, "label": "Standard (2K)"}
                ],
                "role_presets": [
                    {"id": "tdd_tester", "name": "TDD & Unit Testing", "prompt": "Focus on unit tests."}
                ],
                "quick_actions": [
                    {"id": "run_tests", "label": "Run Tests", "prompt": "./gradlew test"}
                ],
                "workspaces": [
                    {"id": "android", "name": "pocket-assistant", "subpath": "pocket-assistant"}
                ]
            }
        """.trimIndent()

        val resp = json.decodeFromString<ClaudeOptionsResponse>(raw)
        assertEquals("ok", resp.status)
        assertEquals(1, resp.models.size)
        assertEquals("claude-3-7-sonnet", resp.models[0].short_id)
        assertEquals(1, resp.permission_modes.size)
        assertEquals("bypassPermissions", resp.permission_modes[0].id)
        assertEquals(2048, resp.thinking_presets[0].tokens)
        assertEquals("tdd_tester", resp.role_presets[0].id)
        assertEquals("run_tests", resp.quick_actions[0].id)
        assertEquals("pocket-assistant", resp.workspaces[0].subpath)
    }

    @Test
    fun testApprovalModelsSerializationAndDeserialization() {
        val pendingJson = """
            {
                "pending": [
                    {
                        "request_id": "ab12cd34",
                        "action": "Delete temp branch",
                        "details": "git branch -D tmp",
                        "session_id": "sess-9",
                        "status": "pending",
                        "created_at": 1700000000.0
                    }
                ]
            }
        """.trimIndent()

        val pendingResp = json.decodeFromString<PendingApprovalsResponse>(pendingJson)
        assertEquals(1, pendingResp.pending.size)
        assertEquals("ab12cd34", pendingResp.pending[0].request_id)
        assertEquals("Delete temp branch", pendingResp.pending[0].action)
        assertEquals("git branch -D tmp", pendingResp.pending[0].details)
        assertEquals("pending", pendingResp.pending[0].status)

        val decisionReq = ApprovalDecisionRequest(approved = false, reason = "Not now")
        val encoded = json.encodeToString(ApprovalDecisionRequest.serializer(), decisionReq)
        val decoded = json.decodeFromString<ApprovalDecisionRequest>(encoded)
        assertFalse(decoded.approved)
        assertEquals("Not now", decoded.reason)

        val decisionRespJson = """
            {
                "status": "declined",
                "request": {
                    "request_id": "ab12cd34",
                    "action": "Delete temp branch",
                    "status": "declined",
                    "reason": "Not now"
                }
            }
        """.trimIndent()
        val decisionResp = json.decodeFromString<ApprovalDecisionResponse>(decisionRespJson)
        assertEquals("declined", decisionResp.status)
    }

    @Test
    fun testEmbeddingsSerializationAndDeserialization() {
        val raw = """
            [
                [0.1, 0.2, 0.3],
                [0.4, 0.5, 0.6]
            ]
        """.trimIndent()

        val embeddings = json.decodeFromString<List<List<Float>>>(raw)
        assertEquals(2, embeddings.size)
        assertEquals(3, embeddings[0].size)
        assertEquals(0.1f, embeddings[0][0], 0.0001f)
        assertEquals(0.6f, embeddings[1][2], 0.0001f)

        val original = listOf(listOf(0.7f, 0.8f), listOf(0.9f, 1.0f))
        val encoded = json.encodeToString(kotlinx.serialization.serializer<List<List<Float>>>(), original)
        val decoded = json.decodeFromString<List<List<Float>>>(encoded)
        assertEquals(original, decoded)
    }
}

