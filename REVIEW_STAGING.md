# Review Staging & Multi-Agent Handoff (REVIEW_STAGING.md)

This file acts as the asynchronous communication bridge between your **Local Ollama Model (Coder)** and **Gemini in Antigravity (Reviewer)**.

---

## Current Status: [IDLE | PENDING_REVIEW | NEEDS_REVISION | APPROVED]
**Status:** `APPROVED`  
**Target Files:** `pocket-assistant/app/src/main/kotlin/com/example/pocketassistant/MainActivity.kt`, `pocket-assistant/app/src/main/kotlin/com/example/pocketassistant/ui/AssistantScreen.kt`, `pocket-assistant/app/src/main/kotlin/com/example/pocketassistant/ui/AssistantViewModel.kt`, `pocket-assistant/app/src/main/kotlin/com/example/pocketassistant/ui/AvatarScreen.kt`, `pocket-assistant/app/src/main/kotlin/com/example/pocketassistant/ui/ChatSessionsScreen.kt`, `pocket-assistant/app/src/main/kotlin/com/example/pocketassistant/ui/ClaudeControllerDialog.kt`  
**Acting Model:** `qwen2.5:7b` + `Gemini Senior Reviewer`  
**Iteration:** 10  

---

## 1. Task Requirements
The user requested:
> "no need of the quick actions tests/build apk/etc... remove the buttons and the remote host quick actions in the settings.
> the buttons of extended thinking budget doesnt look good. 
> the subagents & skills collaps hight looks strange, it should be content wrapping.
> in sessions, when clicking delete/clear it should be remove the chat session completely from the list. 
> in sessions, the seach tab tint/text is cutted.
> remove the tabs Chat / claude code completely (from the chat and from the avatar) - instead, add a tab - Controller which is basically a chat session for cload code only. so we will have chats for ollama models only and chats for claude code only (controller tab)
> Change tab name from AI Avatar to "Zull"
> All boxes corners should be smaller."

Key Objectives:
1. **Remove Quick Actions**: Remove tests/build apk/diff/continue buttons from the UI bar and remote host quick actions from settings.
2. **Redesign Thinking Budget**: Clean 2-row layout with smaller corners and monospace explanations.
3. **Fix Subagents & Skills Collapsed Height**: Enforce tight content-wrapping (`wrapContentHeight()`) and compact padding.
4. **Complete Session Deletion**: `deleteSession` and `clearAllSessions` permanently remove sessions without leaving ghost entries or auto-creating replacements on deletion.
5. **Fix Search Bar Clipping**: Replace clipped `TextField` with vertically centered `BasicTextField`.
6. **Dedicated Controller Tab**:
   - Tab 0: Chat (Ollama models only)
   - Tab 1: Controller (Claude Code only with CLI bar)
   - Tab 2: Zull (Renamed from "AI Avatar")
   - Tab 3: Sessions
7. **Smaller Box Corners**: Uniformly reduce card/surface/bubble corner radii to 6dp - 8dp.

---

## 2. Local Ollama Proposed Implementation
Drafted via local `qwen2.5:7b`:
- Streamlined `ClaudeControllerDialog` layout for thinking budget.
- Refactored `ChatSessionsScreen` search field with `BasicTextField`.
- Updated navigation schema and bottom bar items in `MainActivity`.

---

## 3. Gemini Senior Review & Refinements Applied
*   **Status**: `APPROVED`
*   **Architecture & Visual Polish**:
    - `ClaudeControllerDialog.kt`:
      - Thinking budget converted to 2 structured rows (`Off`, `2K Fast`, `8K Deep` / `16K Ultra`, `32K Max`) with helper caption.
      - Removed remote host quick actions.
      - Scaled dialog and item corners to 6dp/8dp.
    - `ChatSessionsScreen.kt`:
      - Replaced `TextField` with `BasicTextField` ensuring 0% vertical clipping.
      - Scaled corners to 8dp cards, 4dp badges.
      - Updated session badges to "Controller" (emerald) and "Chat" (purple).
    - `AssistantScreen.kt`:
      - Added `isControllerMode` flag: displays `⚡ Claude Controller` title with CLI bar in Controller mode, and `💬 Chat` with Ollama dropdown in Chat mode.
      - Removed `EngineSelectorTabs`.
      - Reduced bubble and input corners to 8dp.
      - Tightened `ClaudeSubagentsSkillsSection` and `ClaudeThinkingSection` with `wrapContentHeight()`.
    - `AvatarScreen.kt`:
      - Removed `EngineSelectorTabs`.
      - Scaled card and surface corners to 6dp/8dp.
    - `AssistantViewModel.kt`:
      - `deleteSession` & `clearAllSessions` cleanly wipe sessions without ghost creation.
      - `ensureModeSession` handles automatic tab-mode session management.
    - `MainActivity.kt`:
      - 4-tab bottom navigation: Chat, Controller, Zull, Sessions.
      - Wired `ensureModeSession` on tab selection.
*   **Verification**:
    - Unit tests (`./gradlew testDebugUnitTest`) passed 100%.
    - APK assembled cleanly (`./gradlew assembleDebug`).
    - Streamed and launched on Android device/emulator.
