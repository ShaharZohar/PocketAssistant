#!/usr/bin/env python3
"""Unit tests for scripts/delegate-ollama.py (drafted via local Ollama qwen2.5:7b, reviewed by Gemini)."""

import importlib.util
import io
import json
import os
import sys
import unittest
import urllib.error
from unittest.mock import MagicMock, patch

MODULE_PATH = os.path.join(os.path.dirname(os.path.abspath(__file__)), "delegate-ollama.py")
SPEC = importlib.util.spec_from_file_location("delegate_ollama", MODULE_PATH)
delegate_ollama = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(delegate_ollama)


class TestDelegateOllama(unittest.TestCase):
    @patch("urllib.request.urlopen")
    def test_query_ollama_happy_path(self, mock_urlopen):
        mock_resp = MagicMock()
        mock_resp.read.return_value = json.dumps(
            {"message": {"content": "  def foo(): pass  "}}
        ).encode("utf-8")
        mock_urlopen.return_value.__enter__.return_value = mock_resp

        result = delegate_ollama.query_ollama(
            model="qwen2.5:7b", prompt="Write foo", task_type="helper", temperature=0.2
        )

        self.assertEqual(result, "def foo(): pass")
        req = mock_urlopen.call_args[0][0]
        payload = json.loads(req.data.decode("utf-8"))
        self.assertEqual(payload["model"], "qwen2.5:7b")
        self.assertEqual(payload["messages"][0]["content"], delegate_ollama.SYSTEM_PROMPTS["helper"])
        self.assertEqual(payload["messages"][1]["content"], "Write foo")
        self.assertFalse(payload["stream"])
        self.assertEqual(payload["options"]["temperature"], 0.2)

    @patch("urllib.request.urlopen")
    def test_query_ollama_unknown_task_type_falls_back_to_default(self, mock_urlopen):
        mock_resp = MagicMock()
        mock_resp.read.return_value = b'{"message": {"content": "ok"}}'
        mock_urlopen.return_value.__enter__.return_value = mock_resp

        result = delegate_ollama.query_ollama("qwen2.5:7b", "hello", task_type="unknown_type")

        self.assertEqual(result, "ok")
        req = mock_urlopen.call_args[0][0]
        payload = json.loads(req.data.decode("utf-8"))
        self.assertEqual(payload["messages"][0]["content"], delegate_ollama.SYSTEM_PROMPTS["default"])

    @patch("urllib.request.urlopen")
    def test_query_ollama_http_error_with_body(self, mock_urlopen):
        mock_urlopen.side_effect = urllib.error.HTTPError(
            delegate_ollama.OLLAMA_API_URL, 404, "Not Found", {}, io.BytesIO(b"model missing")
        )
        result = delegate_ollama.query_ollama("bad-model", "hi")
        self.assertEqual(result, "HTTP Error 404: Not Found - model missing")

    @patch("urllib.request.urlopen")
    def test_query_ollama_http_error_without_fp(self, mock_urlopen):
        mock_urlopen.side_effect = urllib.error.HTTPError(
            delegate_ollama.OLLAMA_API_URL, 500, "Server Error", {}, None
        )
        result = delegate_ollama.query_ollama("qwen2.5:7b", "hi")
        self.assertEqual(result, "HTTP Error 500: Server Error - ")

    @patch("urllib.request.urlopen")
    def test_query_ollama_url_error(self, mock_urlopen):
        mock_urlopen.side_effect = urllib.error.URLError("Connection refused")
        result = delegate_ollama.query_ollama("qwen2.5:7b", "hi")
        self.assertIn("Error connecting to Ollama", result)
        self.assertIn("Connection refused", result)

    def test_main_cli_arguments(self):
        with patch.object(delegate_ollama, "query_ollama", return_value="generated code") as mock_q, \
             patch.object(sys, "argv", ["delegate-ollama.py", "--model", "gemma4:31b", "--type", "test", "--prompt", "add tests", "--temp", "0.3"]), \
             patch("builtins.print") as mock_print:
            delegate_ollama.main()
            mock_q.assert_called_once_with(
                model="gemma4:31b", prompt="add tests", task_type="test", temperature=0.3
            )
            mock_print.assert_called_once_with("generated code")


if __name__ == "__main__":
    unittest.main()
