# Claude Code Guidelines & Multi-Agent Context (CLAUDE.md)

Welcome Claude Code! You are operating in a **hybrid development environment** shared with **Google Antigravity (Gemini)** and **Local Ollama Models**.

---

## 🛠️ Environment Configuration & Capabilities

- **Primary Orchestrator in IDE**: Google Antigravity (Gemini 3.8 / Pro).
- **Local Ollama Daemon**: Running at `http://localhost:11434`.
  - Available local models:
    - `qwen2.5:7b` (High-speed subtasks, ~2-3s latency)
    - `gemma4:31b` (Deep local reasoning, edge case reviews)
- **Local Helper Bridge**: `python3 scripts/delegate-ollama.py` or MCP tools if enabled.

---

## ⚡ Task Delegation Protocol

To optimize performance and save token context:
1. **Delegate Small Utility Functions & Regexes**:
   - Instead of generating heavy repetitive boilerplate, test files, or complex regexes from scratch, use the local Ollama worker:
     ```bash
     python3 scripts/delegate-ollama.py --model qwen2.5:7b --prompt "Write a TypeScript debounce function with tests"
     ```
   - Or call the local Ollama MCP tool if configured in `.mcp.json`.
2. **Respect Antigravity Changes**:
   - Always run `git status` before beginning a session. Antigravity may have applied structural refactorings or created architectural plans.
3. **Execution Commands**:
   - Environment check: `npm run check` or `bash scripts/check-environment.sh`
   - Test suite: `npm test` or `pytest`

---

## 📝 Commit Conventions
When finishing a feature or fix via Claude Code:
- Use conventional commits prefixed with `[Claude]`:
  `git commit -m "feat(module): [Claude] implement feature X"`
