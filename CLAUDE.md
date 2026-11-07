# Claude Code Guidelines: Local-First with Gemini Gatekeeper (CLAUDE.md)

Welcome Claude Code! In this repository, development follows an **Ollama-first, Gemini-reviewed** workflow.

---

## ⚡ Workflow Rules

1. **Direct Code & Test Authorship**:
   - When the user asks to build, implement, write, create, or test code (e.g. *"lets build some unit tests"*), **write the code and test files directly**.
   - **DO NOT** trigger the `/code-review` skill or subagent unless the user explicitly asks for a code review (e.g. *"review my code"* or *"run a review"*).
   - Never report metadata nits on tracking files (`REVIEW_STAGING.md`, `TASKS.md`, `MASTER_PLAN.md`) when asked to code.

2. **Local Ollama Execution**:
   - For writing functions, algorithms, and tests, prioritize querying the local Ollama daemon (`qwen2.5:7b` / `gemma4:31b` at `http://localhost:11434`) or executing via the local model backend.
   - Use `python3 scripts/review_loop.py --task "<task>" --file "<file>"` to automatically generate and stage code for Gemini review.

3. **Gemini Review Handoff**:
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

4. **Verification Commands**:
   - Android Kotlin Tests: `cd pocket-assistant && export JAVA_HOME="/opt/homebrew/Cellar/openjdk@17/17.0.20/libexec/openjdk.jdk/Contents/Home" && ./gradlew testDebugUnitTest --no-daemon`
   - Android Build: `cd pocket-assistant && ./gradlew assembleDebug --no-daemon`
   - Python Tests: `python3 -m unittest discover scripts/`
   - Health check: `bash scripts/check-environment.sh`
