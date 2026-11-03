---
description: Enforces Ollama-First coding with Gemini Code Review and Refinement.
always_on: true
---

# Ollama-First with Gemini Reviewer Rule

1. Whenever creating new code or resolving issues, delegate initial draft creation to local Ollama models (`qwen2.5:7b` / `gemma4:31b`) via the Ollama MCP server.
2. Gemini acts as Code Reviewer: inspect the local model's output for logic bugs, typing issues, and edge cases.
3. If defects or quality improvements are identified, feed the review critique back into the Ollama conversation turn to refine the implementation before writing files.
4. Support asynchronous handoffs via `REVIEW_STAGING.md`.
