# Review Staging & Multi-Agent Handoff (REVIEW_STAGING.md)

This file acts as the asynchronous communication bridge between your **Local Ollama Model (Coder)** and **Gemini in Antigravity (Reviewer)**.

---

## Current Status: [IDLE | PENDING_REVIEW | NEEDS_REVISION | APPROVED]
**Status:** `APPROVED`  
**Target File:** `pocket-assistant/app/src/main/kotlin/com/example/pocketassistant/ui/AssistantScreen.kt`  
**Acting Model:** `qwen2.5:7b` + `Gemini Senior Reviewer`  
**Iteration:** 8  

---

## 1. Task Requirements
The user requested:
> "in claude code session, I see all the thinking phase, but it's kind of a mass. I want to see it ordered like with a span/collapse sections. in overal, the user want the bottom line, the response. If you are adding the thinking phase, it should be in span/collapse way, less mass and more constructed in the box message."

Structured Collapsible Thinking Section:
1. Prioritize bottom-line response: Collapsed by default so user immediately sees final answer without endless scrolling.
2. Collapsed summary: `💭 Thought Process` (or `💭 Thinking in progress...`), word count badge (`X words`), single-line italicized preview snippet, and `Show Details ▼` toggle.
3. Expanded inspection: Monospace scrollable container bounded to `maxHeight = 260.dp` with horizontal divider and `Collapse ▲` button.
4. Seamless integration: Smooth animated height transition (`animateContentSize`), embedded cleanly inside the Claude emerald message card.

---

## 2. Local Ollama Proposed Implementation
Drafted by `qwen2.5:7b` via `ollama_chat`:
- Created `ClaudeThinkingSection` composable with `isExpanded` state.
- Bounded inner thinking box with `Modifier.heightIn(max = 260.dp).verticalScroll(rememberScrollState())`.
- Integrated word count and preview line in collapsed state.

---

## 3. Gemini Review Feedback
*   **Status**: `APPROVED`
*   **Architectural & UX Verification**:
    - Replaced the unconstrained `Surface` in `MessageBubble` with `ClaudeThinkingSection`.
    - Thinking section maintains collapsed state across streaming recompositions without jarring expansions.
    - User response (`msg.content`) remains immediately prominent and unhindered.
*   **Verification**:
    - `./gradlew testDebugUnitTest` passed cleanly.
    - `./gradlew assembleDebug` built successfully.
    - Streamed install to paired device `100.117.128.74` with `Success`.
