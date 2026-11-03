# Multi-Agent Coordination Protocol (AGENTS.md)

This repository is actively developed and maintained by a **Tri-Brain Collaborative AI System**:
1. **Antigravity (Gemini)**: Strategic Architect, Workspace Coordinator, Multi-file Refactoring, UI/GUI pair programmer.
2. **Claude Code (Anthropic CLI)**: Terminal Execution Specialist, autonomous test-driven loops, CLI refactoring.
3. **Local Ollama Models (`qwen2.5:7b`, `gemma4:31b`)**: Fast, zero-cost, private subtask workers for helper functions, unit tests, regexes, and sanity audits.

---

## 🤝 Rules of Co-Existence

### 1. File Ownership and Non-Colliding Edits
- Before making significant modifications, check `git status` or `git diff` to ensure no conflicting changes from another agent are uncommitted.
- Commit or stage changes incrementally with clear messages indicating the acting agent:
  - `git commit -m "feat(auth): [Antigravity] architect token refresh logic"`
  - `git commit -m "test(auth): [Claude/Ollama] add unit tests for token validator"`

### 2. Delegating to Local Ollama
Whenever generating self-contained code modules:
- **Fast Tier (`qwen2.5:7b`)**: Use for utility functions, boilerplate, regexes, mock datasets, and unit tests (Jest/Vitest/Pytest).
- **Deep Reasoning Tier (`gemma4:31b`)**: Use for algorithmic complexity reviews, tricky edge-case audits, and architectural validation.
- Antigravity delegates via built-in MCP (`ollama_chat` / `ollama_generate`).
- Claude Code delegates via MCP tools (`.mcp.json`) or CLI helper (`python3 scripts/delegate-ollama.py`).

### 3. Project Structure
- `src/` — Main application logic.
- `tests/` — Test suites.
- `scripts/` — Automation scripts, agent bridge utilities, and validation tools.
- `docs/` — Architectural records and RFCs.
- `CLAUDE.md` — Specific guidelines ingested by Claude Code CLI.
- `GEMINI.md` — Specific guidelines ingested by Antigravity (Gemini).

### 4. Code Quality & Standards
- Keep functions modular (<50 lines where feasible).
- Always include type annotations (TypeScript / Python type hints).
- Write co-located or mirrored unit tests for every new business logic function.
