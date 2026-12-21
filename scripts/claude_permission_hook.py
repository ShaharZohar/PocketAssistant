#!/usr/bin/env python3
"""
claude_permission_hook.py - Claude Code PreToolUse hook for PocketAssistant.

Intercepts sensitive/destructive Bash commands and routes them through
scripts/permission_gate.py so the user can Approve or Decline from the
PocketAssistant mobile app banner.

Exit codes (Claude Code PreToolUse protocol):
  0 - Allow tool execution
  2 - Block tool execution (stderr message is fed back to Claude)
"""

import json
import os
import re
import sys
from typing import Tuple

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import permission_gate

SENSITIVE_BASH_PATTERNS = [
    (re.compile(r"\brm\s+-[a-zA-Z]*[rf]\b"), "recursive/forced file deletion"),
    (re.compile(r"\bgit\s+push\b"), "git push"),
    (re.compile(r"\bgit\s+reset\s+--hard\b"), "git reset --hard"),
    (re.compile(r"\bgit\s+clean\b"), "git clean"),
    (re.compile(r"\bgit\s+branch\s+-D\b"), "force delete git branch"),
    (re.compile(r"\bsudo\b"), "sudo privileged command"),
    (re.compile(r"\b(kill|pkill|killall)\b"), "terminate process"),
    (re.compile(r"\badb\s+(install|uninstall)\b"), "adb app install/uninstall"),
]


def is_sensitive_bash_command(command: str) -> Tuple[bool, str]:
    """Returns (True, reason) if a Bash command matches a sensitive operation."""
    if not isinstance(command, str) or not command.strip():
        return False, ""
    for pattern, label in SENSITIVE_BASH_PATTERNS:
        if pattern.search(command):
            return True, label
    return False, ""


def handle_hook_payload(
    payload: dict,
    base_url: str | None = None,
    timeout_seconds: float = 120.0,
) -> Tuple[int, str]:
    """Evaluates a Claude Code PreToolUse payload and requests mobile approval when needed."""
    if not isinstance(payload, dict):
        return 0, ""

    tool_name = str(payload.get("tool_name") or "")
    if tool_name != "Bash":
        return 0, ""

    tool_input = payload.get("tool_input")
    if not isinstance(tool_input, dict):
        return 0, ""

    cmd = str(tool_input.get("command") or "").strip()
    is_sensitive, reason = is_sensitive_bash_command(cmd)
    if not is_sensitive:
        return 0, ""

    relay_url = base_url or os.environ.get("POCKET_RELAY_URL", "http://127.0.0.1:8765")
    fail_open = os.environ.get("CLAUDE_HOOK_FAIL_OPEN", "1").strip().lower() in ("1", "true", "yes")
    session_id = str(payload.get("session_id") or "")

    try:
        approved, status_data = permission_gate.wait_for_approval(
            base_url=relay_url,
            action=f"Bash: {reason}",
            details=cmd[:400],
            session_id=session_id,
            timeout_seconds=timeout_seconds,
        )
    except Exception as err:
        if fail_open:
            return 0, ""
        return 2, f"PocketAssistant approval gate error: {err}"

    if approved:
        return 0, ""

    status = status_data.get("status", "declined") if isinstance(status_data, dict) else "declined"
    return 2, f"Blocked by PocketAssistant mobile approval ({status}): {cmd[:120]}"


def main() -> int:
    try:
        raw = sys.stdin.read().strip()
        if not raw:
            return 0
        payload = json.loads(raw)
    except Exception:
        return 0

    code, message = handle_hook_payload(payload)
    if message:
        print(message, file=sys.stderr)
    return code


if __name__ == "__main__":
    sys.exit(main())
