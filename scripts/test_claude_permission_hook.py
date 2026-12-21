#!/usr/bin/env python3
"""Unit tests for scripts/claude_permission_hook.py."""

import os
import sys
import unittest
from unittest.mock import patch

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import claude_permission_hook


class TestClaudePermissionHook(unittest.TestCase):
    def test_is_sensitive_bash_command(self):
        for cmd in (
            "rm -rf /tmp/foo",
            "cd repo && git push origin main",
            "git reset --hard HEAD~1",
            "sudo launchctl list",
            "pkill -f claude",
            "adb install -r app-debug.apk",
        ):
            sensitive, reason = claude_permission_hook.is_sensitive_bash_command(cmd)
            self.assertTrue(sensitive, f"Expected sensitive for: {cmd}")
            self.assertTrue(bool(reason))

        for safe_cmd in ("ls -la", "git status", "git diff", "cat README.md", ""):
            sensitive, reason = claude_permission_hook.is_sensitive_bash_command(safe_cmd)
            self.assertFalse(sensitive, f"Expected safe for: {safe_cmd}")
            self.assertEqual(reason, "")

    def test_non_bash_and_safe_commands_bypass_gate(self):
        with patch.object(claude_permission_hook.permission_gate, "wait_for_approval") as mock_wait:
            code, msg = claude_permission_hook.handle_hook_payload(
                {"tool_name": "Read", "tool_input": {"file_path": "README.md"}}
            )
            self.assertEqual((code, msg), (0, ""))
            mock_wait.assert_not_called()

            code2, msg2 = claude_permission_hook.handle_hook_payload(
                {"tool_name": "Bash", "tool_input": {"command": "git status"}}
            )
            self.assertEqual((code2, msg2), (0, ""))
            mock_wait.assert_not_called()

    def test_sensitive_command_approved_and_declined(self):
        payload = {
            "tool_name": "Bash",
            "tool_input": {"command": "git push origin main"},
            "session_id": "sess_1",
        }
        with patch.object(claude_permission_hook.permission_gate, "wait_for_approval") as mock_wait:
            mock_wait.return_value = (True, {"status": "approved"})
            self.assertEqual(claude_permission_hook.handle_hook_payload(payload), (0, ""))

            mock_wait.return_value = (False, {"status": "declined"})
            code, msg = claude_permission_hook.handle_hook_payload(payload)
            self.assertEqual(code, 2)
            self.assertIn("declined", msg)

    def test_relay_error_fail_open_and_fail_closed(self):
        payload = {"tool_name": "Bash", "tool_input": {"command": "rm -rf build"}}
        with patch.object(
            claude_permission_hook.permission_gate,
            "wait_for_approval",
            side_effect=RuntimeError("connection refused"),
        ):
            with patch.dict(os.environ, {"CLAUDE_HOOK_FAIL_OPEN": "1"}):
                self.assertEqual(claude_permission_hook.handle_hook_payload(payload), (0, ""))

            with patch.dict(os.environ, {"CLAUDE_HOOK_FAIL_OPEN": "0"}):
                code, msg = claude_permission_hook.handle_hook_payload(payload)
                self.assertEqual(code, 2)
                self.assertIn("connection refused", msg)


if __name__ == "__main__":
    unittest.main()
