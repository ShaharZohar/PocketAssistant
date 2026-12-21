# PocketAssistant

**Repository:** [https://github.com/ShaharZohar/PocketAssistant](https://github.com/ShaharZohar/PocketAssistant)

A production-grade, multi-agent development environment and mobile AI assistant that unifies:
1. **Google Antigravity (Gemini)** — Lead System Architect, Multi-file Context, IDE GUI & Visual Diffs.
2. **Claude Code (Anthropic CLI)** — Terminal-Native Execution Specialist, autonomous test-and-repair loops.
3. **Local Ollama Models (`qwen2.5:7b`, `gemma4:31b`)** — Zero-cost, private, high-speed subtask engines for helpers, unit tests, regexes, and sanity audits.

---

## 📱 PocketAssistant Screenshots & Demo

| AI Avatar & Voice | Assistant Identity & Settings | Chat Interface | System Telemetry |
| :---: | :---: | :---: | :---: |
| ![Avatar Screen](docs/screenshots/avatar_screen.png) | ![Settings Dialog](docs/screenshots/settings_dialog.png) | ![Chat Screen](docs/screenshots/chat_screen.png) | ![System Telemetry](docs/screenshots/system_telemetry_screen.png) |

| Regular AI Chat (`gemma4:31b`) | Claude Code Controller & `/` Commands | `/status` Shortcut Demo | Claude Code Task Execution |
| :---: | :---: | :---: | :---: |
| ![AI Chat Demo](docs/screenshots/demo_ai_chat.png) | ![Controller & Slash Commands](docs/screenshots/controller_screen.png) | ![Slash Status Demo](docs/screenshots/demo_slash_chat.png) | ![Claude Code Demo](docs/screenshots/demo_claude_chat.png) |

🎥 **Demo Videos:** [Claude Code Demo (demo.mp4)](docs/screenshots/demo.mp4) • [`/` Shortcut Demo (demo_slash.mp4)](docs/screenshots/demo_slash.mp4)

---

## 🏗️ Architecture Overview

```
                      ┌──────────────────────────────────────────────┐
                      │             SHARED WORKSPACE                 │
                      │  (CLAUDE.md • GEMINI.md • AGENTS.md • Git)   │
                      └──────────────┬────────────────┬──────────────┘
                                     │                │
            ┌────────────────────────┴───┐        ┌───┴────────────────────────┐
            │   ANTIGRAVITY (IDE/GUI)   │        │     CLAUDE CODE (CLI)      │
            │   • Architecture & plans   │        │   • Autonomous terminal    │
            │   • Multi-file refactoring │        │   • TDD test-and-fix loop  │
            │   • Visual git & diffs     │        │   • Direct shell execution │
            └──────────────┬─────────────┘        └───┬────────────────────────┘
                           │                          │
               MCP (Built-in)                         │ MCP (.mcp.json)
                           │                          │ / LiteLLM Proxy
                           ▼                          ▼
                      ┌──────────────────────────────────────────────┐
                      │             LOCAL OLLAMA MODELS              │
                      │   • qwen2.5:7b (Fast subtasks, 2-3s)         │
                      │   • gemma4:31b (Deep reasoning & audits)     │
                      │   • Zero token cost • 100% Private & Offline │
                      └──────────────────────────────────────────────┘
```

---

## ⚡ Quick Start

### 1. Set this folder as your active workspace
Open Antigravity and open the repository root folder.

### 2. Verify Your Environment
Run the diagnostic script from your terminal:
```bash
npm run check
# or
bash scripts/check-environment.sh
```

### 3. Running Claude Code in the Shared Environment

#### Option A: Hybrid Mode (Claude 3.7 API + Local Ollama MCP)
Run Claude Code directly inside Antigravity's integrated terminal:
```bash
claude
# or if not installed globally:
npx @anthropic-ai/claude-code
```
Claude Code automatically loads:
- `CLAUDE.md` for project conventions and etiquette.
- `.mcp.json` to gain access to local Ollama MCP tools.

#### Option B: 100% Local Mode (Offline, Zero API Cost)
Route Claude Code through Ollama via LiteLLM:
```bash
bash scripts/run-claude-ollama.sh qwen2.5:7b
```

---

## 🤝 Division of Labor & Workflow Guide

| Role | Antigravity (Gemini) | Claude Code | Local Ollama (`qwen2.5:7b` / `gemma4:31b`) |
| :--- | :--- | :--- | :--- |
| **System Design & Specs** | ⭐ Primary Architect | Reviewer / Exec | — |
| **Terminal TDD Loops** | Optional | ⭐ Primary Runner | — |
| **Helper Functions & Regex** | Delegates via MCP | Delegates via MCP/Script | ⭐ Generates in 2-3s |
| **Unit Test Suites** | Delegates via MCP | Delegates via MCP/Script | ⭐ Generates in 2-3s |
| **Sanity / Algorithmic Review**| Coordinates | Coordinates | ⭐ Deep check (`gemma4:31b`) |

---

## 📁 Repository Manifest

- `CLAUDE.md` — Instructions read automatically by Claude Code.
- `GEMINI.md` — System prompt additions read by Antigravity.
- `AGENTS.md` — Shared multi-agent protocol and collision avoidance rules.
- `.mcp.json` — Model Context Protocol config for Claude Code linking local Ollama.
- `.agents/rules/hybrid-agent-protocol.md` — Antigravity rule enforcing local Ollama delegation.
- `scripts/check-environment.sh` — Environment health-check script.
- `scripts/run-claude-ollama.sh` — Claude Code launcher supporting hybrid and 100% local modes.
- `scripts/delegate-ollama.py` — Standalone zero-dependency Python CLI to query local Ollama models.
- `scripts/permission_gate.py` & `scripts/claude_permission_hook.py` — Remote mobile Approve/Decline gate and Claude Code `PreToolUse` hook for sensitive Bash commands.
- `pocket-assistant/` — **PocketAssistant** Android app (Kotlin / Jetpack Compose) supporting customizable assistant name & persona, voice, AI avatar, live System Telemetry (`Stats` tab), remote approval banners, split landscape layout, and Tailscale remote connectivity.
- `docs/` — Full project documentation ([docs/README.md](docs/README.md)).
- `package.json` — Convenience scripts for package management and testing.

---

## 📄 License

This project is licensed under the **MIT License** — see the [LICENSE](LICENSE) file for details.

> THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY, FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM, OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE SOFTWARE.


