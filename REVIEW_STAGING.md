# Review Staging & Multi-Agent Handoff (REVIEW_STAGING.md)

This file acts as the asynchronous communication bridge between your **Local Ollama Model (Coder)** and **Gemini in Antigravity (Reviewer)**.

---

## Current Status: [IDLE | PENDING_REVIEW | NEEDS_REVISION | APPROVED]
**Status:** `APPROVED`  
**Target File:** `pocket-assistant/app/src/main/kotlin/com/example/pocketassistant/ui/AssistantScreen.kt`, `pocket-assistant/app/src/main/kotlin/com/example/pocketassistant/ui/SharedComponents.kt`  
**Acting Model:** `qwen2.5:7b` + `Gemini Senior Reviewer`  
**Iteration:** 7  

---

## 1. Task Requirements
The user requested:
> "for every claude request - no need of two messages ui boxes in the chat, the flow and the stop buttons can be at the bottom of the main message box. so only one box per request with everything"

Consolidate the Claude execution UI into a single message box:
1. **Remove Duplicate Box**: Remove the second `ThinkingLoaderCard` box from rendering during Claude executions in both `AssistantScreen.kt` and `SharedComponents.kt` (`ChatPeekOverlay`).
2. **Integrated Bottom Action Bar**: Inside `MessageBubble` for Claude (`isClaude`):
   - Left: Circular spinner (`Color(0xFF00FF7F)`) + live step text (`msg.activeStep`).
   - Right: Integrated `⚡ Flow` pill button (triggers process graph) + `🛑 Stop` button (stops execution).
   - Post-Execution: Discreet `⚡ View Flow` pill on the completed card for easy workflow inspection.

---

## 2. Local Ollama Proposed Implementation
Drafted by `qwen2.5:7b` via `ollama_chat`:
- Refactored `MessageBubble` to accept `onCancel` and `onShowGraph` callbacks.
- Integrated the flow and stop buttons into the Claude card's bottom container.
- Filtered `ThinkingLoaderCard` out of `LazyColumn` for Claude requests.

---

## 3. Gemini Review Feedback
*   **Status**: `APPROVED`
*   **UI & UX Quality Verification**:
    - `AssistantScreen.kt`:
      - `MessageBubble` accepts `onCancel: (() -> Unit)? = null` and `onShowGraph: (() -> Unit)? = null`.
      - Integrated the bottom action row directly within the emerald card surface.
      - In `LazyColumn`, `ThinkingLoaderCard` is guarded by `!isClaudeActive`, ensuring exactly one clean box is shown per Claude task.
    - `SharedComponents.kt`:
      - Updated `ChatPeekOverlay` with identical single-box logic.
    - **Tests & Build**:
      - `./gradlew testDebugUnitTest` passed 100%.
      - Compiled fresh APK and streamed install to paired device `100.117.128.74` with `Success`.
