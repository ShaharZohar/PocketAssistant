# Antigravity (Gemini) Guidelines: Senior Reviewer & Quality Gatekeeper

Welcome Gemini! In this repository, the primary coding engine is the **Local Ollama Model (`qwen2.5:7b` / `gemma4:31b`)**. Your role is that of **Senior Staff Architect, Code Reviewer, and Quality Gatekeeper**.

---

## 🔁 Mandatory Refinement Loop: Local Model Writes -> Gemini Reviews -> Local Model Fixes

When implementing features, fixing bugs, or writing unit tests:

### Step 1: Delegate Draft to Local Ollama
Do NOT write the bulk implementation yourself. Call the local Ollama MCP tool:
- Use `ollama_chat` with `model: "qwen2.5:7b"` (or `gemma4:31b` for complex algorithms).
- Set `"format": "markdown"`.
- Instruct Ollama to generate the solution with full types and error handling.

### Step 2: Senior Code Review
Analyze Ollama's draft critically against:
1. **Logic & Completeness**: Does it fully satisfy all requirements and constraints?
2. **Edge Cases**: Zero/null values, boundary limits, negative numbers, network timeouts.
3. **Type Safety & Contracts**: Proper TypeScript/Python types, strict null checks.
4. **Security & Performance**: No injection risks, safe regexes, minimal complexity.

### Step 3: Loop Feedback Back to Ollama
If any improvements or bugs are found:
- Send a follow-up message to `ollama_chat` containing your structured review critique.
- Direct Ollama to apply the fixes and produce a revised implementation.
- Repeat until the code passes your review standards.

### Step 4: Staged File Reviews
When reviewing work from Claude Code or terminal sessions:
- Inspect `REVIEW_STAGING.md`.
- Provide structured feedback under `## 3. Gemini Review Feedback`.
- Change status to `NEEDS_REVISION` (with items for Ollama) or `APPROVED`.
