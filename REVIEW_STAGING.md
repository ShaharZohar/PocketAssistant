# Review Staging & Multi-Agent Handoff (REVIEW_STAGING.md)

This file acts as the asynchronous communication bridge between your **Local Ollama Model (Coder)** and **Gemini in Antigravity (Reviewer)**.

---

## Current Status: [IDLE | PENDING_REVIEW | NEEDS_REVISION | APPROVED]
**Status:** `APPROVED`  
**Target File:** `pocket-assistant/app/src/test/kotlin/com/example/pocketassistant/data/ClaudeRelayServiceTest.kt`, `AssistantViewModelTest.kt`, `scripts/test_claude_relay_server.py`  
**Acting Model:** `qwen2.5:7b` + `Gemini Senior Reviewer`  
**Iteration:** 3  

---

## 1. Task Requirements
Implement comprehensive unit tests for the Zull Assistant project:
1. `ClaudeRelayServiceTest.kt`:
   - Unit tests for `ClaudeEventChunk` JSON deserialization with KotlinX Serialization across all event types (`start`, `thinking`, `tool_use`, `subagent`, `flow_step`, `heartbeat`, `done`, `error`).
   - Unit tests for `SystemProcessesResponse` and `ClaudeHealthResponse`.
2. `AssistantViewModelTest.kt`:
   - Unit tests for `detectEmotion` covering `ANGRY`, `HAPPY`, `CURIOUS`, `NEUTRAL`.
   - Unit tests for `DisplayMessage` properties, thinking block, terminal states, and KotlinX JSON serialization roundtrip.
3. `scripts/test_claude_relay_server.py`:
   - Python `unittest` suite for `init_master_plan`, `record_plan_step`, `finalize_master_plan` using temporary files.

---

## 2. Local Ollama Proposed Implementation
Drafted by `qwen2.5:7b` with test cases for event chunks, emotion detection, display messages, and plan synchronization.

---

## 3. Gemini Review Feedback
*   **Status**: `APPROVED`
*   **Architectural Hardening**:
    1. Replaced `Gson` and `Robolectric` with pure JVM `kotlinx.serialization.json.Json` to ensure rapid, deterministic testing without Android SDK mock errors.
    2. Moved `detectEmotion` to `AssistantViewModel.Companion` with forwarding helper on the instance for 100% binary/call-site compatibility, allowing pure JVM testing without invoking `android.os.Build` reflection.
    3. Designed `test_claude_relay_server.py` using `tempfile.TemporaryDirectory` with actual file verification rather than brittle OS mocks.



