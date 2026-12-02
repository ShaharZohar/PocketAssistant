#!/usr/bin/env python3
"""Unit tests for scripts/mcp_fetch.py (drafted via local Ollama qwen2.5:7b, reviewed by Gemini)."""

import io
import json
import os
import sys
import unittest
from unittest.mock import MagicMock, patch

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import mcp_fetch


class TestMCPFetch(unittest.TestCase):
    def test_clean_html_strips_scripts_styles_and_normalizes_whitespace(self):
        html = (
            "<html><head><SCRIPT>alert(1)</SCRIPT>"
            "<Style>body{color:red}</Style></head>"
            "<body><p>Hello<br>World<br/>!</p><ul><li>Item 1</li><li>Item 2</li></ul></body></html>"
        )
        cleaned = mcp_fetch.clean_html(html)
        self.assertNotIn("alert(1)", cleaned)
        self.assertNotIn("color:red", cleaned)
        self.assertIn("Hello\nWorld\n!", cleaned)
        self.assertIn("Item 1\nItem 2", cleaned)

    def test_clean_html_truncates_at_10000_chars(self):
        long_html = "<p>" + ("a" * 12000) + "</p>"
        cleaned = mcp_fetch.clean_html(long_html)
        self.assertEqual(len(cleaned), 10000)

    @patch("urllib.request.build_opener")
    def test_handle_fetch_html_response(self, mock_build_opener):
        mock_resp = MagicMock()
        mock_resp.headers.get.return_value = "text/html; charset=utf-8"
        mock_resp.headers.get_content_charset.return_value = "utf-8"
        mock_resp.read.return_value = b"<html><body><p>Hello <b>World</b></p></body></html>"
        mock_build_opener.return_value.open.return_value.__enter__.return_value = mock_resp

        result = mcp_fetch.handle_fetch("https://example.com")
        self.assertEqual(result, [{"type": "text", "text": "Hello  World"}])

    @patch("urllib.request.build_opener")
    def test_handle_fetch_plain_text_truncates(self, mock_build_opener):
        mock_resp = MagicMock()
        mock_resp.headers.get.return_value = "text/plain"
        mock_resp.headers.get_content_charset.return_value = "utf-8"
        mock_resp.read.return_value = ("x" * 10500).encode("utf-8")
        mock_build_opener.return_value.open.return_value.__enter__.return_value = mock_resp

        result = mcp_fetch.handle_fetch("https://example.com/raw.txt")
        self.assertEqual(len(result), 1)
        self.assertEqual(len(result[0]["text"]), 10000)

    @patch("urllib.request.build_opener")
    def test_handle_fetch_exception(self, mock_build_opener):
        mock_build_opener.return_value.open.side_effect = RuntimeError("network down")
        result = mcp_fetch.handle_fetch("https://example.com")
        self.assertEqual(result, [{"type": "text", "text": "Error fetching https://example.com: network down"}])

    @patch("mcp_fetch.handle_fetch", return_value=[{"type": "text", "text": "fetched"}])
    def test_main_jsonrpc_loop(self, mock_fetch):
        requests = "\n".join([
            json.dumps({"jsonrpc": "2.0", "id": 1, "method": "initialize"}),
            json.dumps({"jsonrpc": "2.0", "method": "notifications/initialized"}),
            json.dumps({"jsonrpc": "2.0", "id": 2, "method": "tools/list"}),
            json.dumps({
                "jsonrpc": "2.0",
                "id": 3,
                "method": "tools/call",
                "params": {"name": "fetch", "arguments": {"url": "https://example.com"}},
            }),
            json.dumps({"jsonrpc": "2.0", "id": 4, "method": "ping"}),
            "not valid json",
            json.dumps({"jsonrpc": "2.0", "id": 99, "method": "unknown/method"}),
        ]) + "\n"

        fake_stdout = io.StringIO()
        with patch.object(sys, "stdin", io.StringIO(requests)), \
             patch.object(sys, "stdout", fake_stdout):
            mcp_fetch.main()

        lines = [json.loads(line) for line in fake_stdout.getvalue().strip().splitlines()]
        self.assertEqual(len(lines), 5)
        self.assertEqual(lines[0]["id"], 1)
        self.assertEqual(lines[0]["result"]["serverInfo"]["name"], "fetch-mcp")
        self.assertEqual(lines[1]["id"], 2)
        self.assertEqual(lines[1]["result"]["tools"], mcp_fetch.TOOLS)
        self.assertEqual(lines[2]["id"], 3)
        self.assertEqual(lines[2]["result"]["content"], [{"type": "text", "text": "fetched"}])
        mock_fetch.assert_called_once_with("https://example.com")
        self.assertEqual(lines[3], {"jsonrpc": "2.0", "id": 4, "result": {}})
        self.assertEqual(lines[4]["id"], 99)
        self.assertEqual(lines[4]["error"]["code"], -32601)


if __name__ == "__main__":
    unittest.main()
