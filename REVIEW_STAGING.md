# Review Staging & Multi-Agent Handoff (REVIEW_STAGING.md)

This file acts as the asynchronous communication bridge between your **Local Ollama Model (Coder)** and **Gemini in Antigravity (Reviewer)**.

---

## Current Status: [IDLE | PENDING_REVIEW | NEEDS_REVISION | APPROVED]
**Status:** `APPROVED`  
**Target Files:** `pocket-assistant/app/src/main/kotlin/com/example/pocketassistant/ui/AssistantViewModel.kt`, `pocket-assistant/app/src/main/kotlin/com/example/pocketassistant/ui/AssistantScreen.kt`  
**Acting Model:** `qwen2.5:7b` + `Gemini Senior Reviewer`  
**Iteration:** 12  

---

## 1. Task Requirements
The user requested:
> "Use gemini and impersonate my ollama models here, so I will have a persona of highly motivated AI Developer assistant, allow me to ask him questions on architecture, programming, infrastructure, mobile and web development. The name of the assistant is Zull. he was created to help me and guide me around complex topics and development learning and tasks"
> "perfect, add it to my assistant project here so by using the app, I will be answered by Zull"

Key Objectives:
1. **Zull System Persona**: Embed an authoritative, highly motivated AI developer system prompt into Ollama chat requests in the Android app.
2. **Assistant Attribution**: Set sender to `"Zull"` across chat messages, status notifications, and thinking states.
3. **Domain Coverage**: Ensure the prompt instructs the model to guide and advise across software architecture, programming, infrastructure/DevOps, mobile and web development.

---

## 2. Local Ollama Proposed Implementation
Drafted via `qwen2.5:7b`:
- Added `ZULL_SYSTEM_PROMPT` constant.
- Updated `executeOllamaChat` to prepend `ChatMessage(role = "system", content = ZULL_SYSTEM_PROMPT)` to history.
- Replaced `"Chat"` with `"Zull"` in `DisplayMessage` and `_activeAgentTag`.

---

## 3. Gemini Senior Review & Refinements Applied
*   **Status**: `APPROVED`
*   **Architecture & Safety**:
    - `AssistantViewModel.kt`:
      - Defined `ZULL_SYSTEM_PROMPT` emphasizing software architecture, clean code, infra, and mobile/web development with a proactive engineering mindset.
      - Prepend system prompt to every outgoing Ollama stream request without polluting persisted `chatHistory` with duplicate system messages.
      - Updated `_activeAgentTag`, `_thinkingStatus` (`"✨ Zull (model) is thinking..."`), and `DisplayMessage` sender to `"Zull"`.
    - `AssistantScreen.kt`:
      - Display `"✨ Zull"` badge on assistant message bubbles.
      - Updated thinking loader to show `"✨ Zull is thinking..."`.
*   **Verification**:
    - `./gradlew testDebugUnitTest` passed with 100% success.
    - `./gradlew assembleDebug` assembled APK cleanly.
    - Stream installed and launched on Samsung tablet `SM_T976B`.
