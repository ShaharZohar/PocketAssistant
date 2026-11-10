---
name: android-compose-dev
description: >-
  Accelerates Android development in pocket-assistant: Jetpack Compose Material3 UI,
  StateFlow and ViewModel state architecture, Coroutine scoping, and Gradle test/build automation.
---

# Android Jetpack Compose Development Skill

Use this skill when developing UI components, ViewModels, or features in `pocket-assistant`.

## Architecture Conventions

1. **StateFlow & ViewModel State**:
   - Expose read-only `StateFlow<T>` from `ViewModel` via `_uiState.asStateFlow()`.
   - In Composables, collect state safely using `collectAsStateWithLifecycle()`:
     ```kotlin
     val uiState by viewModel.uiState.collectAsStateWithLifecycle()
     ```
   - Avoid legacy `LiveData` or mutable variables exposed directly outside ViewModels.

2. **Material3 Design**:
   - Use Material3 color tokens (`MaterialTheme.colorScheme.*`) and typography tokens (`MaterialTheme.typography.*`).
   - Support both Dark and Light themes cleanly.
   - Decompose screens into small, previewable Composable functions with clear state parameter hoisting.

3. **Coroutines & Network Handling**:
   - Launch background network tasks within `viewModelScope.launch`.
   - Wrap I/O operations (`OkHttpClient`, `SSEStream`) in `try/catch` and update UI state cleanly (`isStreaming`, `error`, etc.).

## Verification & Build Commands

Always run builds with `--no-daemon` to avoid daemon lockups in sandboxed or CLI environments:

```bash
# 1. Run Unit Tests
cd pocket-assistant && ./gradlew testDebugUnitTest --no-daemon

# 2. Build Debug APK
cd pocket-assistant && ./gradlew assembleDebug --no-daemon

# 3. Locate compiled output
ls -lh pocket-assistant/app/build/outputs/apk/debug/app-debug.apk
```

## Quick Troubleshooting
- **Gradle Daemon Locks**: If Gradle hangs, kill orphaned workers with `pkill -f gradle`.
- **JDK Requirement**: Use Java 17 (`JAVA_HOME=/opt/homebrew/Cellar/openjdk@17/...`).

