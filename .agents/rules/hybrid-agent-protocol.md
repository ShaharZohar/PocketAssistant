---
description: Enforces hybrid collaboration between Antigravity, Claude Code, and Local Ollama Models.
always_on: true
---

# Hybrid Multi-Agent Rule

- When implementing new utility functions, algorithms, or unit tests, delegate generation to the local Ollama MCP server using `qwen2.5:7b` (fast subtask tier).
- Before refactoring files, verify git cleanliness to avoid conflicting with Claude Code sessions in progress.
- Maintain consistency between `CLAUDE.md`, `GEMINI.md`, and `AGENTS.md`.
