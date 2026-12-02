#!/usr/bin/env python3
"""Unit tests for scripts/review_loop.py (drafted via local Ollama qwen2.5:7b, reviewed by Gemini)."""

import io
import json
import os
import sys
import tempfile
import unittest
import urllib.error
from unittest.mock import MagicMock, patch

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import review_loop


class TestReviewLoop(unittest.TestCase):
    @patch("urllib.request.urlopen")
    def test_call_ollama_happy_path(self, mock_urlopen):
        mock_resp = MagicMock()
        mock_resp.read.return_value = json.dumps({"message": {"content": "  code  "}}).encode("utf-8")
        mock_urlopen.return_value.__enter__.return_value = mock_resp

        result = review_loop.call_ollama([{"role": "user", "content": "hi"}], model="qwen2.5:7b", temperature=0.2)
        self.assertEqual(result, "code")

    @patch("urllib.request.urlopen")
    def test_call_ollama_http_error_exits(self, mock_urlopen):
        mock_urlopen.side_effect = urllib.error.HTTPError(
            review_loop.OLLAMA_URL, 500, "Server Error", {}, io.BytesIO(b"boom")
        )
        with self.assertRaises(SystemExit) as cm:
            review_loop.call_ollama([{"role": "user", "content": "hi"}])
        self.assertIn("Ollama HTTP Error 500", str(cm.exception))
        self.assertIn("boom", str(cm.exception))

    @patch("urllib.request.urlopen")
    def test_call_ollama_url_error_exits(self, mock_urlopen):
        mock_urlopen.side_effect = urllib.error.URLError("down")
        with self.assertRaises(SystemExit) as cm:
            review_loop.call_ollama([{"role": "user", "content": "hi"}])
        self.assertIn("Failed to connect to Ollama", str(cm.exception))

    def test_update_staging_file_default_and_custom_feedback(self):
        with tempfile.TemporaryDirectory() as tmpdir:
            staging_path = os.path.join(tmpdir, "REVIEW_STAGING.md")
            with patch.object(review_loop, "STAGING_FILE", staging_path):
                review_loop.update_staging_file(
                    status="PENDING_REVIEW",
                    task="Implement parser",
                    model="qwen2.5:7b",
                    iteration=1,
                    draft="def parse(): pass",
                    feedback="",
                    target_file="parser.py",
                )
                with open(staging_path, "r", encoding="utf-8") as f:
                    content = f.read()
                self.assertIn("[PENDING_REVIEW]", content)
                self.assertIn("Implement parser", content)
                self.assertIn("def parse(): pass", content)
                self.assertIn("parser.py", content)
                self.assertIn("Awaiting review from Gemini", content)

                review_loop.update_staging_file(
                    status="PENDING_REVIEW",
                    task="Implement parser",
                    model="qwen2.5:7b",
                    iteration=2,
                    draft="def parse(x): return x",
                    feedback="Handle None",
                    target_file="parser.py",
                )
                with open(staging_path, "r", encoding="utf-8") as f:
                    content2 = f.read()
                self.assertIn("Iteration 2", content2)
                self.assertIn("Handle None", content2)

    @patch("review_loop.update_staging_file")
    @patch("review_loop.call_ollama", return_value="initial draft")
    def test_main_initial_draft_mode(self, mock_call, mock_update):
        with patch.object(sys, "argv", ["review_loop.py", "--task", "Build X", "--file", "x.py", "--model", "qwen2.5:7b"]):
            review_loop.main()
        mock_call.assert_called_once()
        mock_update.assert_called_once_with(
            status="PENDING_REVIEW",
            task="Build X",
            model="qwen2.5:7b",
            iteration=1,
            draft="initial draft",
            target_file="x.py",
        )

    @patch("review_loop.update_staging_file")
    @patch("review_loop.call_ollama", return_value="revised draft")
    def test_main_revision_mode(self, mock_call, mock_update):
        with patch.object(
            sys,
            "argv",
            ["review_loop.py", "--task", "Build X", "--file", "x.py", "--model", "gemma4:31b", "--feedback", "Fix edge case"],
        ):
            review_loop.main()
        messages = mock_call.call_args[0][0]
        self.assertTrue(any("Fix edge case" in m["content"] for m in messages))
        mock_update.assert_called_once_with(
            status="PENDING_REVIEW",
            task="Build X",
            model="gemma4:31b",
            iteration=2,
            draft="revised draft",
            feedback="Addressed prior review:\nFix edge case",
            target_file="x.py",
        )


if __name__ == "__main__":
    unittest.main()
