# Staged Review Log (REVIEW_STAGING.md)

## 1. Feature / Task
Neural Male Voice Reading Service (`scripts/tts_service.py`) using `edge-tts` with Azure Neural Voices:
- Hebrew Male: `he-IL-AvriNeural`
- English Male Default: `en-US-GuyNeural`
- English Male Studio: `en-US-ChristopherNeural`

## 2. Author Draft (Ollama `qwen2.5:7b`)
- Drafted `scripts/tts_service.py` with text cleaning, language detection, and audio chunk streaming.
- Drafted unit test specifications in `scripts/test_tts_service.py`.

## 3. Gemini Review Feedback
- **Review Items Addressed**:
  1. API correctness: `edge_tts.Communicate` async streaming pattern fixed (`async for chunk in communicate.stream()`).
  2. Cache thread-safety: Resolved lock scoping so that network streaming occurs outside `threading.Lock()` while cache read/write is strictly synchronized.
  3. Punctuation preservation: Preserved sentence-ending punctuation (`.`, `,`, `?`, `!`, `-`) so neural TTS maintains conversational breathing and pauses.
  4. Event loop safety: Added thread pool executor fallback for synchronous calls invoked inside pre-existing event loops.
- **Unit Test Verification**: 6/6 tests passing (`test_contains_hebrew`, `test_detect_voice`, `test_clean_text_for_speech`, `test_lru_cache`, `test_synthesize_speech_empty`, `test_synthesize_speech_mocked`).
- **Status**: `APPROVED`

---

## 4. Feature / Task: Relay Server Endpoints (`scripts/claude_relay_server.py`)
- GET `/api/tts/voices`: Returns supported male voices and default tags.
- GET `/api/tts?text=...&voice=...`: Streams synthesized MP3 audio.
- POST `/api/tts`: JSON payload with `{"text": "...", "voice": "...", "rate": "...", "pitch": "..."}` streaming MP3 audio.

## 5. Author Draft (Ollama `qwen2.5:7b`)
- Drafted HTTP handler logic for GET and POST TTS streaming.
- Integrated query parameter parsing and error handling.

## 6. Gemini Review Feedback
- **Review Items Addressed**:
  1. Handled `parse_qs` multi-value dict behavior with safe single-string retrieval.
  2. Enforced `Content-Length` and `Cache-Control: public, max-age=86400` headers on audio responses.
  3. Clean error payloads (JSON with 400 Bad Request on empty text, 500 on synthesis failure).
  4. Unit test suite updated: all 13 tests in `scripts/test_claude_relay_server.py` pass cleanly.
- **Status**: `APPROVED`

---

## 7. Feature / Task: Android Client Pipeline & Dead Code Pruning (`pocket-assistant`)
- Created `RelayAudioPlayer.kt`: Sequential MP3 audio player streaming from relay server with instant cancellation (`stop()`) and IO cache cleanup.
- Refactored `VoiceManager.kt`:
  - Replaced legacy Android TTS voice scanning with Neural Male Personas:
    - Auto-Detect: Avri (Hebrew) / Guy (English)
    - Hebrew: `he-IL-AvriNeural`
    - English: `en-US-GuyNeural` & `en-US-ChristopherNeural`
    - Offline fallback: Android `TextToSpeech`
  - Integrated `RelayAudioPlayer` with sentence streaming queue and fallback error recovery.
  - Linked host IP updates directly from `AssistantViewModel` to `VoiceManager.setRelayHost()`.
- Pruned Dead Code:
  - Deleted `HebrewDiacritizerService.kt` (Dicta Nakdan external HTTP vocalizer) — saved 126 lines and eliminated 1.5–2.5s network latency per sentence.
  - Removed manufacturer voice parsing (`mapVoiceDisplayName`, `loadAvailableVoices`, `selectDefaultNeuralVoice`, `isPackageInstalled("com.google.android.tts")`).
  - Streamlined `SettingsDialog.kt` voice selection UI.
- Unit Testing & Build:
  - Authored `VoiceManagerTest.kt`: verified Hebrew character detection, text cleaning regexes, and neural male voice constants.
  - Gradle test suite: `testDebugUnitTest` passed cleanly.
  - APK build: `assembleDebug` generated `app-debug.apk`.
- **Status**: `APPROVED`

---

## 8. Feature / Task: UI Glitch Resolutions & Foreground Notification Suppression (`pocket-assistant`)
- **Notification Suppression**: Suppress notifications when the app is in the foreground; show notifications only when backgrounded.
- **Model Chooser UI Fix**: Prevent vertical letter wrapping for long model names (e.g., `gemma4:31b`) and compact top bar action buttons.
- **Thinking Alert Deduplication**: Eliminate duplicate "PocketAssistant is thinking..." alerts under the avatar orb.

## 9. Author Draft (Ollama `qwen2.5:7b`)
- Drafted Jetpack Compose layout updates for `ModelSelectorDropdown` enforcing `maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis`.
- Drafted lifecycle state tracking hooks and conditional alert rendering.

## 10. Gemini Review Feedback
- **Review Items Addressed**:
  1. **Foreground Notification Isolation**:
     - Wired `AppLifecycleTracker.isAppInForeground` in `MainActivity.kt` `onStart()`, `onResume()`, and `onStop()`.
     - Automatically invokes `TaskMonitorService.cancelAllNotifications(this)` whenever the app enters foreground.
     - Background transitions (`onStop()`) dynamically trigger `TaskMonitorService.startTask()` if a task is actively running (`isProcessing`), ensuring background operations stay alive with ongoing notifications.
  2. **Model Selector Pill & Top Bar Layout**:
     - Redesigned `ModelSelectorDropdown` in `SharedComponents.kt` into a sleek horizontal pill (`🧠 <model> ▼`) with `maxLines = 1`, `softWrap = false`, and `TextOverflow.Ellipsis`.
     - Compacted the 5 action buttons in `AvatarScreen.kt` from default 48dp to 32dp with 18dp icons, leaving ample width (>220dp) for long model tags like `gemma4:31b`.
  3. **Thinking Alert Deduplication**:
     - In `AvatarScreen.kt`, suppressed the redundant State Title text when `isProcessing` or `effectiveState == AvatarVisualState.THINKING`.
     - The single dedicated holographic card with `CircularProgressIndicator` cleanly displays the active status without duplicate messages.
- **Status**: `APPROVED`

---

## 11. Feature / Task: Sherpa-ONNX / ivrit.ai Removal & STT Simplification (`pocket-assistant`)
- **Objective**: Remove obsolete on-device Sherpa-ONNX offline Hebrew model and runtime, streamline STT to native Android SpeechRecognizer (Google / Samsung), and reduce APK bloat.

## 12. Author Draft (Ollama `qwen2.5:7b`)
- Drafted removal plan for `SherpaHebrewRecognizer.kt`, `VoiceManager.kt` callbacks, and `SettingsDialog.kt` download UI.

## 13. Gemini Review Feedback
- **Review Items Addressed**:
  1. **Source & Binary Deletions**:
     - Deleted `SherpaHebrewRecognizer.kt` (317 lines deleted).
     - Deleted `pocket-assistant/app/libs/sherpa-onnx-static-link-onnxruntime-2.0.1.aar` (37 MB native library removed).
     - Removed `implementation(files("libs/sherpa-onnx..."))` from `build.gradle.kts`.
  2. **Pipeline Streamlining in `VoiceManager.kt`**:
     - Removed `SherpaHebrewRecognizer` instance and listeners.
     - Removed `STT_IVRIT_ONNX`. Kept `STT_LANG_HEBREW`, `STT_LANG_AUTO`, and `STT_LANG_ENGLISH`.
     - Direct routing to Android native `SpeechRecognizer` with automatic language tagging.
  3. **UI Modernization in `SettingsDialog.kt` & `AssistantScreen.kt`**:
     - Replaced complex engine choices, 70MB HuggingFace download buttons, and progress bars with a clean 3-chip language selector (`[ 🇮🇱 עברית ]`, `[ 🌐 Auto ]`, `[ 🇺🇸 English ]`).
     - Cleaned up quick language toggle pill in `AssistantScreen.kt`.
  4. **Build & APK Size Optimization**:
     - `testDebugUnitTest` passed cleanly.
     - APK size dramatically reduced from **43 MB down to 20 MB** (over 50% size reduction).
     - Streamed and verified live on Samsung Galaxy S24 (`SM_S921B`).
- **Status**: `APPROVED`
