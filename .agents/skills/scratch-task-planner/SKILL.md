---
name: scratch-task-planner
description: >-
  Enforces atomic task planning and isolated execution in scratch/sessions/<session_id>/
  for Claude Code. Prevents repository root clutter (no loose MASTER_PLAN.md, TASKS.md,
  or CLAUDE.md in root) and mandates unit test verification.
---

# Scratch Task Planner Skill

Use this skill whenever starting a new feature, bug fix, or refactor in Claude Code to keep the workspace clean, isolated, and verified.

## Core Rules

1. **Strict Scratch Isolation**:
   - All session plans, progress notes, and execution logs must reside inside `scratch/sessions/<session_id>/`.
   - Never write `MASTER_PLAN.md`, `TASKS.md`, `CLAUDE.md`, or temporary logs to the repository root.

2. **Clean Starting Baseline**:
   - Do not perform unprompted git history or project reviews unless explicitly requested by the user.
   - Start directly by planning the user's specific request.

3. **Atomic Task Progression**:
   - Break requests down into clear, measurable steps.
   - For every component or function implemented, write corresponding unit tests before marking the step complete.

## Workflow

### 1. Identify or Create Session Directory
```bash
SESSION_ID="${SESSION_ID:-$(date +%s)}"
SESSION_DIR="scratch/sessions/${SESSION_ID}"
mkdir -p "${SESSION_DIR}"
```

### 2. Track Execution Trace in Session Space
- Maintain local plan in `${SESSION_DIR}/MASTER_PLAN.md`
- Record task execution in `${SESSION_DIR}/TASKS.md`
- Append output logs to `${SESSION_DIR}/session.log`

### 3. Verify Before Committing
Run relevant project tests:
- Python relay daemon: `python3 -m unittest scripts/test_claude_relay_server.py`
- Android unit tests: `cd pocket-assistant && ./gradlew testDebugUnitTest --no-daemon`

### 4. Cleanup
When the session is closed or cleared, session files inside `${SESSION_DIR}` are automatically wiped by the relay daemon (`/api/claude/session/close`).

