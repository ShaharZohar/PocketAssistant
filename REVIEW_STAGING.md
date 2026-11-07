# Review Staging & Multi-Agent Handoff (REVIEW_STAGING.md)

This file acts as the asynchronous communication bridge between your **Local Ollama Model (Coder)** and **Gemini in Antigravity (Reviewer)**.

---

## Current Status: [IDLE | PENDING_REVIEW | NEEDS_REVISION | APPROVED]
**Status:** `APPROVED`  
**Target Files:** `pocket-assistant/app/src/main/kotlin/com/example/pocketassistant/ui/AssistantViewModel.kt`, `pocket-assistant/app/src/main/kotlin/com/example/pocketassistant/ui/AssistantScreen.kt`, `pocket-assistant/app/src/test/kotlin/com/example/pocketassistant/ui/AssistantViewModelTest.kt`  
**Acting Model:** `qwen2.5:7b` + `Gemini Senior Reviewer`  
**Iteration:** 9  

---

## 1. Task Requirements
The user requested:
> "I still see in a claude code message some subagents info and skills... all of this info should be there, but in span/collapse way. so the user will see the result bottom line"

Key Objectives:
1. **Preserve All Details**: Subagent executions (`🤖`), skill invocations (`🧩`), and tool calls (`🛠️`) must be retained and structured.
2. **Span / Collapse UI**: Encapsulate all subagents, skills, and tools into a collapsible section (`ClaudeSubagentsSkillsSection`), collapsed by default with a compact summary pill (`🤖 Subagents & Skills (X items) [Show Details ▼]`).
3. **Clean Bottom-Line Response**: Ensure `content` shown prominently to the user is 100% pure final response/action, stripped of raw execution prefixes and intermediate status dumps.

---

## 2. Local Ollama Proposed Implementation
Drafted by `qwen2.5:7b` via `ollama_chat`:
- Added `SubagentStep(type, name, description)` data model.
- Proposed `cleanBottomLineContent` text cleaner.
- Proposed collapsible `ClaudeSubagentsSkillsSection` component with expand/collapse toggle.

---

## 3. Gemini Senior Review & Refinements Applied
*   **Status**: `APPROVED`
*   **Architecture & Data Safety**:
    - Added `SubagentStep` with `@Serializable` and added `subagentSteps: List<SubagentStep> = emptyList()` to `DisplayMessage`, ensuring backward-compatible JSON serialization.
    - Updated `AssistantViewModel`'s Claude event collector:
      - Tools (`tool_use`) are classified into `skill`, `subagent`, or `tool`.
      - Subagents (`subagent`) are captured with agent name and task description.
      - Stopped dumping raw `🛠️ [...]` and `🤖 [...]` strings into `claudeOutput`.
      - Implemented `parseStepsAndCleanContent(rawContent, currentSteps)` to extract any streamed or legacy markers from `content` and return pure bottom-line text.
    - Updated `ClaudeSubagentsSkillsSection` in Compose:
      - Collapsed by default taking minimal vertical space with a summary badge (`X subagents, Y skills`) and latest step preview.
      - Expanded view is vertically scrollable up to `maxHeight = 240.dp` with badges for `🧩 SKILL`, `🤖 AGENT`, and `🛠️ TOOL`.
*   **Verification**:
    - `AssistantViewModelTest.kt` passes with 100% success on serialization roundtrips and text extraction.
    - `./gradlew testDebugUnitTest` passed cleanly.
    - `./gradlew assembleDebug` built successfully.
    - Deployed and installed APK onto paired mobile device `100.117.128.74` with `Success`.
