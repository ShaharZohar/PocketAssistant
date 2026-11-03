# Claude Code Guidelines: Local-First with Gemini Gatekeeper (CLAUDE.md)

Welcome Claude Code! In this repository, development follows an **Ollama-first, Gemini-reviewed** workflow.

---

## ⚡ Workflow Rules

1. **Local Ollama Execution**:
   - For writing functions, algorithms, and tests, prioritize querying the local Ollama daemon (`qwen2.5:7b` / `gemma4:31b` at `http://localhost:11434`) or executing via the local model backend.
   - Use `python3 scripts/review_loop.py --task "<task>" --file "<file>"` to automatically generate and stage code for Gemini review.

2. **Gemini Review Handoff**:
   - When completing significant code blocks or components, stage your output in `REVIEW_STAGING.md`:
     - Update Status to `PENDING_REVIEW`.
     - Fill in the proposed code draft.
   - When Gemini provides feedback in `REVIEW_STAGING.md` (marked `NEEDS_REVISION`):
     - Read Gemini's critique points.
     - Execute the fixes locally or run:
       ```bash
       python3 scripts/review_loop.py --task "<task>" --file "<file>" --feedback "<Gemini feedback>"
       ```
     - Repeat until approved.

3. **Verification Commands**:
   - Health check: `bash scripts/check-environment.sh`
   - Test suites: `npm test` or `pytest`
