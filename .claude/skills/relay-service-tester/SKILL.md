---
name: relay-service-tester
description: >-
  Validates and tests scripts/claude_relay_server.py endpoints, SSE streaming,
  session scratch isolation, terminal viewer lifecycles, and regression test suites.
---

# Claude Relay Service Testing & Diagnostic Skill

Use this skill when developing, refactoring, or troubleshooting `scripts/claude_relay_server.py`.

## Core Relay Topology

The relay server runs locally on port `8765` (`http://127.0.0.1:8765`) and exposes REST, SSE, and session management endpoints.

## Quick Diagnostic Workflows

### 1. Health & Process Check
Verify the daemon is alive and Ollama/Claude binaries are recognized:
```bash
curl -s http://127.0.0.1:8765/health | jq .
curl -s http://127.0.0.1:8765/api/claude/options | jq .
```

### 2. Run the Full Unit Test Suite
Execute the regression test suite covering session scratch isolation, terminal launch scripts, options, and error handling:
```bash
python3 -m unittest scripts/test_claude_relay_server.py
```

### 3. Test Session Lifecycle & Scratch Isolation
Verify that `/api/claude/session/close` and `/api/claude/session/clear` cleanly erase session files without deleting permanent files:
```bash
# Test session cleanup via POST
curl -s -X POST http://127.0.0.1:8765/api/claude/session/close \
  -H "Content-Type: application/json" \
  -d '{"session_id": "test_verification_session"}' | jq .
```

### 4. Test Claude SSE Task Stream
Trigger a minimal task to verify event streaming:
```bash
curl -N -X POST http://127.0.0.1:8765/api/claude \
  -H "Content-Type: application/json" \
  -d '{
    "prompt": "echo hello",
    "session_id": "test_stream_check",
    "permission_mode": "bypassPermissions",
    "open_terminal": false
  }'
```

## Daemon Management
- Start daemon in background: `python3 scripts/claude_relay_server.py`
- Check active process: `lsof -i :8765`
- Terminate stale daemon: `pkill -f claude_relay_server.py`

