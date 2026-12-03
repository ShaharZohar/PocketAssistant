# Setup, Configuration & Settings

## 1. Prerequisites

### Host (macOS)
- **Ollama**: Installed and running (`ollama serve`) with `qwen2.5:7b` and/or `gemma4:31b` pulled (`ollama pull qwen2.5:7b`).
- **Python 3.12+**: Used for host relay and MCP scripts (`/opt/homebrew/bin/python3.12`).
  - Optional Python packages for full feature set:
    - `edge-tts` (required by `scripts/tts_service.py` and `scripts/claude_relay_server.py` for neural voice synthesis)
    - `ddgs` or `duckduckgo-search` (optional; `web_search_engine.py` falls back to Google News RSS and direct DuckDuckGo HTML scraping when absent)
    - `litellm` (optional; required for 100% local Claude Code mode via `scripts/run-claude-ollama.sh`)
- **Node.js & npm**: Required for `npx @anthropic-ai/claude-code` and NPX-based MCP servers (`sequential-thinking`, `memory`).
- **Claude Code CLI**: `npm install -g @anthropic-ai/claude-code` (or run via `npx`).

### Android Build Environment (`pocket-assistant/`)
- **JDK 17**: e.g. `/opt/homebrew/opt/openjdk@17` (`JAVA_HOME=/opt/homebrew/opt/openjdk@17`).
- **Android SDK**: `compileSdk = 36`, `minSdk = 26`, `targetSdk = 36`, ABI `arm64-v8a`.
- **Gradle Wrapper**: `pocket-assistant/gradlew` (uses Gradle 9.1.0).

---

## 2. Environment Variables

| Variable | Component | Purpose | Default / Example |
| :--- | :--- | :--- | :--- |
| `OLLAMA_HOST` | Ollama daemon | Bind address for LAN/Tailscale access | `0.0.0.0:11434` |
| `ANTHROPIC_BASE_URL` | Claude Code / LiteLLM | Redirect Claude CLI to local LiteLLM proxy or relay | `http://localhost:4000` |
| `ANTHROPIC_API_KEY` | Claude Code (local mode) | Dummy key when routing through LiteLLM | `local-ollama` |
| `GOOGLE_API_KEY` / `GOOGLE_SEARCH_KEY` | `web_search_engine.py` | Optional Google Custom Search API key | Unset (uses free RSS/DDG) |
| `GOOGLE_CSE_ID` / `GOOGLE_SEARCH_CX` | `web_search_engine.py` | Optional Google Custom Search Engine ID | Unset |
| `SERPAPI_API_KEY` | `web_search_engine.py` | Optional SerpAPI key for Google search | Unset |
| `JAVA_HOME` | Gradle | JDK 17 path for building/testing `pocket-assistant` | `/opt/homebrew/opt/openjdk@17` |

---

## 3. Configuration Files

### `.mcp.json` (Workspace Root)
Registers stdio MCP servers for Claude Code:
- `ollama` → `python3 scripts/mcp_ollama.py`
- `fetch` → `python3 scripts/mcp_fetch.py`
- `search` → `python3 scripts/mcp_search.py`
- `sequential-thinking` → `npx -y @modelcontextprotocol/server-sequential-thinking`
- `memory` → `npx -y @modelcontextprotocol/server-memory`

### `scripts/litellm_config.yaml`
Maps Anthropic Claude model names (`claude-3-7-sonnet-20250219`, `claude-3-5-sonnet-20241022`, `claude-3-5-haiku-20241022`, `claude-3-opus-20240229`, `claude-opus-5-5`, and wildcard `*`) to `ollama_chat/qwen2.5:7b` at `http://localhost:11434` with `drop_params: true` and `modify_params: true`.

### `package.json` Scripts
- `npm run check` → `bash scripts/check-environment.sh` (verifies Ollama, Node, Claude CLI, LiteLLM, rules files, `.mcp.json`)
- `npm run review:start` → `python3 scripts/review_loop.py`
- `npm run claude:hybrid` → `claude` (Anthropic API + local Ollama MCP)
- `npm run claude:local` → `bash scripts/run-claude-ollama.sh` (interactive selector for Hybrid vs 100% Local LiteLLM mode on port `4000`)
- `npm run ollama:models` → `ollama list`
- `npm run ollama:test` → `python3 scripts/delegate-ollama.py --model qwen2.5:7b --prompt 'Write a TypeScript debounce function'`

---

## 4. Tailscale Remote Setup (Mobile ↔ Mac)

1. **Mac**: Install Tailscale (`brew install tailscale` or tailscale.com), sign in, and note your Mac's Tailscale IP (`100.x.y.z`).
2. **Android**: Install Tailscale from Google Play, sign in to the same Tailnet, and enable the VPN.
3. **Start Mac Services**:
   ```bash
   # 1. Start Ollama bound to all interfaces
   OLLAMA_HOST=0.0.0.0:11434 ollama serve

   # 2. Start the Relay Server on port 8765
   python3 scripts/claude_relay_server.py
   ```
   The relay server binds to `0.0.0.0:8765` and prints the detected Tailscale URL.

---

## 5. Android App Settings (`SettingsDialog.kt`)

Inside **PocketAssistant** (`pocket-assistant`), tap the **Settings** icon to configure:
- **Assistant Name & Persona**: Customize your assistant's display name (default `PocketAssistant`) and system specifications/persona prompt, persisted in `SharedPreferences`.
- **Host Connection IP**: Enter your Mac's Tailscale IP (`100.x.y.z`), LAN IP (`192.168.x.y`), or emulator loopback (`10.0.2.2`). All requests target port `8765` on the relay server.
- **Model Selection & Sync**: Syncs installed Ollama models from `/api/tags` and selects the active chat model (default `qwen2.5:7b`).
- **Speech-to-Text (STT) Language**: Switch recognition locale (e.g., English `en-US` / Hebrew `he-IL`).
- **Voice & Neural TTS**: Choose between host Neural TTS voices (`he-IL-AvriNeural`, `en-US-GuyNeural`, `en-US-ChristopherNeural`) or Android on-device `TextToSpeech` voices.
- **Speech Rate & Pitch**: Sliders to adjust voice playback speed and pitch.
