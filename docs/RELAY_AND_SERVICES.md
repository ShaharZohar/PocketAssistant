# Relay Server & Host Services

## 1. Claude Relay Server (`scripts/claude_relay_server.py`)

A threaded Python HTTP/SSE gateway listening on `0.0.0.0:8765` that bridges the Android app (`pocket-assistant/`) to local Ollama, Claude Code CLI, Neural TTS, Web Search, and APK distribution.

### GET Endpoints
| Path | Description |
| :--- | :--- |
| `/health`, `/api/health` | Service health check (relay gateway, Ollama, LiteLLM, Claude CLI status) |
| `/api/hello` | Handshake / capability discovery endpoint |
| `/api/claude/options`, `/api/claude/config` | Returns available Claude Code CLI configuration and options |
| `/api/processes`, `/api/agents`, `/api/system/processes`, `/api/flow` | Live agent & subprocess status for the Android Process Diagram & Service Health dialogs |
| `/api/plan`, `/api/tasks`, `/api/master-plan` | Reads and serves `MASTER_PLAN.md` and `TASKS.md` progress state |
| `/api/tags`, `/api/version` | Proxies directly to Ollama (`http://127.0.0.1:11434`) to list installed models and version |
| `/api/tts/voices` | Lists available Neural TTS voices and aliases |
| `/api/tts` | Synthesizes speech MP3 audio from query parameters (`text`, `voice`, `rate`) |
| `/apk`, `/download`, `/zull`, `/ZullAssistant.apk`, `/PocketAssistant.apk` | Serves the compiled Android APK directly over HTTP for quick phone installation |

### POST Endpoints
| Path | Description |
| :--- | :--- |
| `/api/claude` | Executes a Claude Code CLI task (`claude -p`) and streams SSE events (`start`, `thinking`, `tool_use`, `subagent`, `flow_step`, `heartbeat`, `result`, `done`, `error`) |
| `/api/claude/session/close`, `/api/claude/session/clear` | Closes or clears active Claude Code session state |
| `/api/chat`, `/api/generate` | Proxies streaming NDJSON chat/generate requests to Ollama (`http://127.0.0.1:11434`) |
| `/v1/*` | Proxies OpenAI/Anthropic-compatible requests to LiteLLM (`http://127.0.0.1:4000`) |
| `/api/tts` | Synthesizes MP3 audio from a JSON body (`text`, `voice`, `rate`) |

---

## 2. Neural TTS Service (`scripts/tts_service.py`)

Powered by `edge-tts`, providing natural male-priority voices with automatic language routing:

- **Hebrew (`he-IL-AvriNeural`)**: Auto-selected whenever Hebrew Unicode characters (`\u0590-\u05FF`) are detected, or via aliases `he`, `hebrew`, `avri`.
- **English (`en-US-GuyNeural` / `en-US-ChristopherNeural`)**: `Guy` is the default conversational male voice (`en`, `english`, `guy`); `Christopher` is the studio male voice (`christopher`, `studio`).
- **Text Sanitization (`clean_text_for_speech`)**: Strips markdown formatting, code blocks, URLs, and symbols before synthesis.
- **Caching**: Thread-safe `OrderedDict` LRU cache keyed by `(text, voice, rate)` to avoid redundant synthesis.

---

## 3. Unified Web Search Engine (`scripts/web_search_engine.py`)

Multi-tier real-time search engine used by both `mcp_search.py` and `mcp_ollama.py`:

1. **Temporal Detection (`is_temporal_query`)**: Detects English and Hebrew recency keywords (`latest`, `today`, `news`, `היום`, `חדשות`, `עדכון`, etc.) to blend real-time news with web documentation.
2. **Search Tiers**:
   - **Google Custom Search / SerpAPI**: Used automatically when `GOOGLE_API_KEY` + `GOOGLE_CSE_ID` or `SERPAPI_API_KEY` environment variables are set.
   - **Google News RSS (`search_google_news_rss`)**: Zero-key real-time RSS; automatically switches between `hl=en-US&gl=US` and `hl=he&gl=IL` based on `is_hebrew_text`.
   - **DuckDuckGo (`DDGS` + HTML fallback)**: `search_duckduckgo_news`, `search_duckduckgo_text` (with `timelimit`), and `search_duckduckgo_html` (resilient regex parser that unwraps `/l/?uddg=...` redirects).
3. **Page Extraction (`fetch_page_text`)**: Strips `<script>`, `<style>`, `<nav>`, `<footer>`, `<header>`, `<aside>`, decodes HTML entities, rejects binary types (`pdf`, `image`), and truncates to `max_chars`.

---

## 4. MCP Servers & CLI Helpers

- **`scripts/mcp_ollama.py`** (`ollama-mcp`): Exposes `ollama_generate`, `ollama_chat`, `ollama_list_models`, `ollama_web_search`, and `ollama_web_fetch` over JSON-RPC 2.0 stdio.
- **`scripts/mcp_search.py`** (`web-search-mcp`): Exposes `web_search` and `fetch_web_page` over JSON-RPC 2.0 stdio.
- **`scripts/mcp_fetch.py`** (`fetch-mcp`): Standalone HTML-to-text fetcher (`fetch`) capped at 10,000 characters.
- **`scripts/delegate-ollama.py`**: Zero-dependency CLI (`--model`, `--type` in `{default, helper, test, regex, review}`, `--prompt`, `--temp`) targeting `http://localhost:11434/api/chat`.
- **`scripts/review_loop.py`**: Actor-Critic CLI that stages Ollama drafts in `REVIEW_STAGING.md` (iteration 1) and feeds Gemini review critiques (`--feedback`) back to Ollama (iteration 2).
