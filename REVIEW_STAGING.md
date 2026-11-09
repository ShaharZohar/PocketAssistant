# Review Staging & Multi-Agent Handoff (REVIEW_STAGING.md)

This file acts as the asynchronous communication bridge between your **Local Ollama Model (Coder)** and **Gemini in Antigravity (Reviewer)**.

---

## Current Status: [IDLE | PENDING_REVIEW | NEEDS_REVISION | APPROVED]
**Status:** `APPROVED`  
**Target Files:** `pocket-assistant/app/src/main/kotlin/com/example/pocketassistant/MainActivity.kt`, `pocket-assistant/app/src/main/kotlin/com/example/pocketassistant/ui/AvatarScreen.kt`, `pocket-assistant/app/src/main/kotlin/com/example/pocketassistant/ui/SharedComponents.kt`  
**Acting Model:** `qwen2.5:7b` + `Gemini Senior Reviewer`  
**Iteration:** 11  

---

## 1. Task Requirements
The user requested:
> "tabs chat and Zull should be side by side
> Zull assistant will work like chat, only with ollama models, no claude code options while using the avatar . 
> remove the walki talki phrase, it should be just "listen" and "stop""

Key Objectives:
1. **Side-by-side Tabs**: Reorder bottom navigation to place `Chat` and `Zull` adjacent to each other:
   - Tab 0: Chat
   - Tab 1: Zull
   - Tab 2: Controller
   - Tab 3: Sessions
2. **Pure Ollama in Zull (Avatar)**:
   - Remove all Claude Code UI, triggers, badges, and controller dialogs from `AvatarScreen`.
   - Embed `ModelSelectorDropdown` in `AvatarScreen` header for direct Ollama model selection.
   - Enforce `ensureModeSession(AssistantMode.OLLAMA_CHAT)` on Zull entry.
3. **Replace Walkie-Talkie Wording with "Listen" & "Stop"**:
   - Eliminate all references to "Walkie-Talkie".
   - State titles show "Ready", "Listening...", "Speaking...", or "Consulting AI...".
   - Control buttons display simple, direct actions: "Listen" (when idle) and "Stop" (when listening, speaking, or processing) with compact 8dp corners.

---

## 2. Local Ollama Proposed Implementation
Drafted via `qwen2.5:7b`:
- Updated tab index mapping in `MainActivity.kt`.
- Cleaned up `AvatarScreen.kt` state indicators and controls.

---

## 3. Gemini Senior Review & Refinements Applied
*   **Status**: `APPROVED`
*   **Architecture & Polish**:
    - `MainActivity.kt`:
      - Reordered navigation items: `Chat` (0) -> `Zull` (1) -> `Controller` (2) -> `Sessions` (3).
      - Clicking either Chat or Zull ensures `OLLAMA_CHAT` session is active.
      - Selecting Claude session in `ChatSessionsScreen` switches to Tab 2 (`Controller`).
    - `AvatarScreen.kt`:
      - Removed `claudeConfig`, `showClaudeControllerDialog`, and all Claude checks.
      - Integrated `ModelSelectorDropdown` directly into the portrait top bar.
      - Tapping/holding orb triggers listening cleanly without walkie-talkie phrasing.
      - Clear single-action buttons: "Listen" (idle) and "Stop" (listening / speaking / processing).
    - `SharedComponents.kt`:
      - Scaled `ModelSelectorDropdown` shape to `8.dp`.
*   **Verification**:
    - Unit tests (`./gradlew testDebugUnitTest`) passed 100%.
    - APK built cleanly (`./gradlew assembleDebug`).
    - Streamed and verified running on physical Samsung tablet `SM_T976B`.
