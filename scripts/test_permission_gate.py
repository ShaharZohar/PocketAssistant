import os
import sys
import unittest
from unittest.mock import patch

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import permission_gate


class TestPermissionGate(unittest.TestCase):
    @patch("permission_gate._http_json")
    def test_wait_for_approval_approved(self, mock_http):
        mock_http.side_effect = [
            {"request_id": "req123", "status": "pending"},
            {"request_id": "req123", "status": "pending"},
            {"request_id": "req123", "status": "approved"},
        ]

        approved, status = permission_gate.wait_for_approval(
            base_url="http://127.0.0.1:8765",
            action="Run rm -rf build/",
            details="Clean build folder",
            timeout_seconds=10.0,
            poll_interval=0.01,
        )

        self.assertTrue(approved)
        self.assertEqual(status["status"], "approved")
        self.assertEqual(mock_http.call_count, 3)

    @patch("permission_gate._http_json")
    def test_wait_for_approval_declined(self, mock_http):
        mock_http.side_effect = [
            {"request_id": "req456", "status": "pending"},
            {"request_id": "req456", "status": "declined", "reason": "Too risky"},
        ]

        approved, status = permission_gate.wait_for_approval(
            base_url="http://127.0.0.1:8765",
            action="Force push main",
            timeout_seconds=10.0,
            poll_interval=0.01,
        )

        self.assertFalse(approved)
        self.assertEqual(status["status"], "declined")

    @patch("permission_gate._http_json")
    def test_wait_for_approval_timeout(self, mock_http):
        mock_http.return_value = {"request_id": "req789", "status": "pending"}

        approved, status = permission_gate.wait_for_approval(
            base_url="http://127.0.0.1:8765",
            action="Deploy prod",
            timeout_seconds=0.05,
            poll_interval=0.01,
        )

        self.assertFalse(approved)
        self.assertEqual(status["status"], "timeout")

    @patch("permission_gate.wait_for_approval")
    def test_main_exit_codes(self, mock_wait):
        mock_wait.return_value = (True, {"status": "approved"})
        self.assertEqual(permission_gate.main(["--action", "Test ok"]), 0)

        mock_wait.return_value = (False, {"status": "declined"})
        self.assertEqual(permission_gate.main(["--action", "Test no"]), 1)


if __name__ == "__main__":
    unittest.main()
