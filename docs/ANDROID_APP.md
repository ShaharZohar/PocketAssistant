# Android App (`pocket-assistant/` — PocketAssistant)

PocketAssistant is a Kotlin / Jetpack Compose Material 3 Android application (`minSdk = 26`, `targetSdk = 36`) for conversational voice AI, remote Claude Code execution, and live agent monitoring.

---

## 1. Key Features

- **Dual AI Backends**:
  - **Local Ollama Chat (`OllamaService.kt`)**: Streams NDJSON tokens in real time from `/api/chat` and discovers installed models via `/api/tags`.
  - **Remote Claude Code Execution (`ClaudeRelayService.kt`)**: Sends prompts to `/api/claude` and streams structured SSE events (`start`, `thinking`, `tool_use`, `subagent`, `flow_step`, `heartbeat`, `result`, `done`, `error`).
- **Low-Latency Voice Pipeline (`voice/`)**:
  - **Streaming Sentence Chunking**: Accumulates streamed tokens into sentence chunks so speech begins within ~300–400ms while generation continues.
  - **Neural TTS + On-Device Fallback**: `RelayAudioPlayer.kt` streams MP3 audio from `:8765/api/tts` with a sequential queue and instant cancellation; `VoiceManager.kt` manages Android `SpeechRecognizer` (with RMS waveform levels), on-device `TextToSpeech`, barge-in interruption, and hands-free turn-taking.
  - **DevOps Voice Commands (`DevOpsVoiceCommandParser.kt`, `DevOpsVoiceSummarizer.kt`)**: Parses spoken DevOps/Claude commands and summarizes agent tool outputs into concise spoken responses.
- **Background Task Monitoring (`service/`)**:
  - `TaskMonitorService.kt`: Foreground service keeping long-running Claude Code tasks alive when the app is backgrounded, posting progress notifications when `AppLifecycleTracker.isAppInForeground` is `false`.
  - `TaskStateHub.kt` & `TaskActionReceiver.kt`: Broadcasts cancel actions from notification buttons back to active ViewModels.
- **Live System Telemetry (`Stats` Tab — `ui/SystemStatsScreen.kt`)**: Displays real-time Mac host CPU, RAM, and Ollama VRAM progress bars, active task/workspace context, and running daemon status (`:8765`, `:4000`, `:11434`, Claude CLI) from `/api/processes` with 5-second auto-refresh and manual refresh.
- **Remote Approve / Decline Permission Banner (`ui/AssistantScreen.kt`)**: Polls `/api/approvals/pending` and displays an interactive **Approve / Decline** banner at the top of the Chat and Controller screens whenever a sensitive Claude Code `Bash` command is intercepted by `scripts/claude_permission_hook.py`.
- **Session Persistence (`ChatSessionRepository.kt`)**: Saves, loads, renames, and switches multi-turn chat sessions locally.

![System Telemetry Screen](screenshots/system_telemetry_screen.png)

---

## 2. UI Architecture (`ui/`)

| File | Responsibility |
| :--- | :--- |
| `MainActivity.kt` & `Navigation.kt` | Entry point, edge-to-edge setup, `AppLifecycleTracker` updates, Navigation3 host |
| `ui/main/MainScreen.kt` & `MainScreenViewModel.kt` | Root container, split-screen / responsive layout, session drawer |
| `ui/AssistantScreen.kt` & `AssistantViewModel.kt` | Primary chat & voice interface, streaming message bubbles, Claude/Ollama mode toggle |
| `ui/AvatarScreen.kt` | Animated voice avatar & real-time RMS waveform visualizer for hands-free mode |
| `ui/ChatSessionsScreen.kt` | Session history management (create, switch, delete) |
| `ui/SettingsDialog.kt` | Assistant Name & Persona, Host IP, model sync, STT locale, Neural/Device TTS voice, speech rate & pitch |
| `ui/ClaudeControllerDialog.kt` | Controls active Claude Code session (cancel, clear, inspect) |
| `ui/ServiceHealthDialog.kt` | Displays live health of Relay, Ollama, LiteLLM, and Claude CLI from `/health` |
| `ui/AgentProcessDiagramDialog.kt` | Visualizes live agent processes and plan steps from `/api/processes` and `/api/plan` |
| `ui/SystemStatsScreen.kt` | Live host System Telemetry tab (`Stats`): CPU, RAM, Ollama VRAM, active task/workspace, and running processes |
