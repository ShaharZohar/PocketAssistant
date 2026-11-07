# Review Staging & Multi-Agent Handoff (REVIEW_STAGING.md)

This file acts as the asynchronous communication bridge between your **Local Ollama Model (Coder)** and **Gemini in Antigravity (Reviewer)**.

---

## Current Status: [IDLE | PENDING_REVIEW | NEEDS_REVISION | APPROVED]
**Status:** `APPROVED`  
**Target File:** `pocket-assistant/app/src/main/kotlin/com/example/pocketassistant/ui/AssistantViewModel.kt`, `AssistantScreen.kt`, `scripts/claude_relay_server.py`  
**Acting Model:** `qwen2.5:7b` + `Gemini Senior Reviewer`  
**Iteration:** 4  

---

## 1. Task Requirements
1. **Deduplication**: Eliminate duplicate responses from Claude Code so that each task updates a single message in real time, with zero redundant messages appended on completion.
2. **Unified Green UI**: Render all Claude Code messages and responses in the emerald green Claude card style (`Color(0xFF0E1A18)`, `#00FF7F` accents), eliminating the visual clash with raw terminal boxes.
3. **Pill Capsule Status Badge**: Redesign the top-right status badge (`RUNNING` / `✓ Completed` / `⚠️ Stopped`) with snug capsule padding (`RoundedCornerShape(12.dp)`, `padding(horizontal = 8.dp, vertical = 3.dp)`), eliminating any stretched or awkward appearance on mobile viewports.
4. **Server Streaming Guard**: Ensure `scripts/claude_relay_server.py` avoids double-emitting text for both stream deltas and final assistant/result blocks.

---

## 2. Local Ollama Proposed Implementation
Drafted by `qwen2.5:7b` using single-message updates, unified card styling, and compact pill badges.

---

## 3. Gemini Review Feedback
*   **Status**: `APPROVED`
*   **Design & Edge Cases**:
    - Removed `_messages.value = _messages.value + completionMsg` in `executeClaudeTask`: the in-place message at `messageIndex` is updated directly.
    - Routed all `msg.sender == "Claude"` messages into the unified green Claude card in `MessageBubble`.
    - Compacted status badge into an unconstrained pill capsule with horizontal padding 8.dp, vertical padding 3.dp.
    - Added `has_streamed_deltas` flag in `claude_relay_server.py` to prevent redundant `stdout` SSE emission from `assistant` or `result` events when streaming deltas were already forwarded.




