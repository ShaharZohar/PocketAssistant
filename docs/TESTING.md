# Testing Guide

## 1. Python Unit Tests (`scripts/`)

All Python unit tests use the standard library `unittest` and `unittest.mock` (mocking HTTP/stdio/DDGS so tests run offline and deterministically).

### Run Standalone Python Suites
```bash
/opt/homebrew/bin/python3.12 -m unittest \
  scripts/test_delegate_ollama.py \
  scripts/test_review_loop.py \
  scripts/test_mcp_fetch.py \
  scripts/test_mcp_search.py \
  scripts/test_mcp_ollama.py \
  scripts/test_web_search_engine.py -v
```

### Run Relay & TTS Suites (Requires `edge_tts` installed)
```bash
python3 -m unittest discover -s scripts -p "test_*.py" -v
```

### Python Test Inventory
| Test File | Target Module | Coverage Focus |
| :--- | :--- | :--- |
| `scripts/test_delegate_ollama.py` | `scripts/delegate-ollama.py` | `query_ollama` payloads, task prompt fallback, `HTTPError`/`URLError`, CLI `main()` |
| `scripts/test_review_loop.py` | `scripts/review_loop.py` | `call_ollama`, `SystemExit` on HTTP/URL errors, `REVIEW_STAGING.md` generation, draft vs revision CLI modes |
| `scripts/test_mcp_fetch.py` | `scripts/mcp_fetch.py` | `clean_html` tag/script stripping & 10k truncation, `handle_fetch` HTML/text/error, JSON-RPC stdio loop |
| `scripts/test_mcp_search.py` | `scripts/mcp_search.py` | `web_search` & `fetch_web_page` routing, unknown tool & error handling, JSON-RPC stdio loop |
| `scripts/test_mcp_ollama.py` | `scripts/mcp_ollama.py` | `call_ollama` GET/POST, all 5 MCP tools, error handling, JSON-RPC stdio loop |
| `scripts/test_web_search_engine.py` | `scripts/web_search_engine.py` | Temporal & Hebrew detection, Google News RSS, DDG News/Text/HTML unwrapping, CSE/SerpAPI, deduplication, `fetch_page_text`, markdown formatting |
| `scripts/test_tts_service.py` | `scripts/tts_service.py` | Hebrew/English detection, voice aliases, text cleaning, LRU cache *(requires `edge_tts`)* |
| `scripts/test_claude_relay_server.py` | `scripts/claude_relay_server.py` | Plan synchronization, source detection, relay endpoints *(requires `edge_tts`)* |

---

## 2. Android Unit Tests (`pocket-assistant/`)

Android JVM unit tests use **JUnit 4**, **`kotlinx-coroutines-test`**, and JDK `com.sun.net.httpserver.HttpServer` for local HTTP/NDJSON mocking.

### Run Android Unit Tests
```bash
JAVA_HOME=/opt/homebrew/opt/openjdk@17 pocket-assistant/gradlew -p pocket-assistant testDebugUnitTest
```

### Android Test Inventory
| Test File | Target Class |
| :--- | :--- |
| `data/OllamaServiceTest.kt` | `OllamaService` (`/api/tags` model sync, `/api/chat` NDJSON streaming, data class defaults) |
| `data/ClaudeRelayServiceTest.kt` | `ClaudeRelayService` (SSE event chunk deserialization & relay models) |
| `data/ChatSessionRepositoryTest.kt` | `ChatSessionRepository` |
| `data/DataRepositoryTest.kt` | `DefaultDataRepository` |
| `service/TaskStateHubTest.kt` | `TaskStateHub` |
| `service/AppLifecycleTrackerTest.kt` | `AppLifecycleTracker` |
| `voice/VoiceManagerTest.kt` | `VoiceManager` |
| `voice/DevOpsVoiceCommandParserTest.kt` | `DevOpsVoiceCommandParser` |
| `voice/DevOpsVoiceSummarizerTest.kt` | `DevOpsVoiceSummarizer` |
| `ui/AssistantViewModelTest.kt` | `AssistantViewModel` |
| `ui/main/MainScreenViewModelTest.kt` | `MainScreenViewModel` |
| `androidTest/.../MainScreenTest.kt` | `MainScreen` (Compose UI instrumented test) |
