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
}

