# System Architecture

## 1. Tri-Brain Hybrid Development Architecture

The workspace coordinates three complementary AI engines:

1. **Antigravity (Gemini)** — Lead System Architect, multi-file context orchestrator, visual diff reviewer, and quality gatekeeper (configured via `GEMINI.md`, `AGENTS.md`, and `.agents/rules/hybrid-agent-protocol.md`).
2. **Claude Code (Anthropic CLI)** — Terminal-native execution specialist for autonomous coding, shell execution, and TDD loops (configured via `CLAUDE.md` and `.mcp.json`).
3. **Local Ollama Models (`qwen2.5:7b`, `gemma4:31b`)** — Zero-cost, private, offline subtask engines running on `127.0.0.1:11434`:
   - `qwen2.5:7b`: Fast subtask tier (~2–4s) for helper functions, unit tests, regexes, and docstrings.
   - `gemma4:31b`: Deep reasoning tier (~25–45s) for complex algorithms and edge-case audits.

```
                      ┌──────────────────────────────────────────────┐
                      │             SHARED WORKSPACE                 │
                      │  (CLAUDE.md • GEMINI.md • AGENTS.md • Git)   │
                      └──────────────┬────────────────┬──────────────┘
                                     │                │
            ┌────────────────────────┴───┐        ┌───┴────────────────────────┐
            │   ANTIGRAVITY (IDE/GUI)    │        │     CLAUDE CODE (CLI)      │
            │   • Architecture & plans   │        │   • Autonomous terminal    │
            │   • Multi-file refactoring │        │   • TDD test-and-fix loop  │
            │   • Senior code review     │        │   • Direct shell execution │
            └──────────────┬─────────────┘        └───┬────────────────────────┘
                           │                          │
               MCP (Built-in)                         │ MCP (.mcp.json)
                           │                          │ / LiteLLM Proxy (:4000)
                           ▼                          ▼
                      ┌──────────────────────────────────────────────┐
                      │         LOCAL OLLAMA (:11434)                │
                      │   • qwen2.5:7b (Fast subtasks)               │
                      │   • gemma4:31b (Deep reasoning)              │
                      │   • 100% Private & Zero Token Cost           │
                      └──────────────────────────────────────────────┘
```

---

## 2. Actor-Critic Refinement Loop

Defined in `AGENTS.md` and `GEMINI.md`, and automated by `scripts/review_loop.py` using `REVIEW_STAGING.md`:

1. **Author (Ollama / Claude Code)**: Generates initial code or unit test draft and stages it in `REVIEW_STAGING.md` with status `PENDING_REVIEW`.
2. **Reviewer (Gemini)**: Audits logic, edge cases, type safety, and security; writes structured critique under `## 3. Gemini Review Feedback` and sets `NEEDS_REVISION` or `APPROVED`.
3. **Refiner (Ollama / Claude Code)**: Reads critique (e.g. via `python3 scripts/review_loop.py --feedback "..."`) and produces a revised implementation until `APPROVED`.

---

## 3. Remote Mobile-to-Mac Architecture (PocketAssistant)

The Android app (`pocket-assistant/`) communicates with the Mac host over an encrypted **Tailscale WireGuard** mesh (or local LAN / Android emulator loopback `10.0.2.2`):

```
┌──────────────────────────────────┐       Tailscale / LAN       ┌──────────────────────────────────────┐
│   Android App (PocketAssistant)  │ ──────────────────────────► │   Mac Host Relay Server (:8765)      │
│   pocket-assistant/              │   HTTP / SSE / Audio MP3    │   scripts/claude_relay_server.py     │
│                                  │ ◄────────────────────────── │                                      │
│  • AssistantScreen / AvatarScreen│                             │  Routes:                             │
│  • VoiceManager (Android STT/TTS)│                             │   ├─► Ollama Daemon (:11434)         │
│  • RelayAudioPlayer (MP3 stream) │                             │   ├─► LiteLLM Proxy (:4000)          │
│  • TaskMonitorService (FGS)      │                             │   ├─► Claude Code CLI (claude -p)    │
│  • ChatSessionRepository         │                             │   ├─► Neural TTS (tts_service.py)    │
└──────────────────────────────────┘                             │   ├─► Web Search (web_search_engine) │
                                                                 │   └─► APK Download (/apk)            │
                                                                 └──────────────────────────────────────┘
```

---

## 4. MCP Server Layer (`.mcp.json`)

Claude Code and MCP-compatible clients load 5 stdio MCP servers from `.mcp.json`:

| Server Key | Command | Purpose |
| :--- | :--- | :--- |
| `ollama` | `python3 scripts/mcp_ollama.py` | Local `ollama_generate`, `ollama_chat`, `ollama_list_models`, `ollama_web_search`, `ollama_web_fetch` |
| `search` | `python3 scripts/mcp_search.py` | Real-time `web_search` and `fetch_web_page` via `web_search_engine.py` |
| `fetch` | `python3 scripts/mcp_fetch.py` | Lightweight HTML-to-text `fetch` tool (10,000 char cap) |
| `sequential-thinking` | `npx -y @modelcontextprotocol/server-sequential-thinking` | Structured step-by-step reasoning |
| `memory` | `npx -y @modelcontextprotocol/server-memory` | Persistent knowledge graph memory |
