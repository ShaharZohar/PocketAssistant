#!/usr/bin/env python3
"""Unit tests for scripts/mcp_search.py (drafted via local Ollama qwen2.5:7b, reviewed by Gemini)."""

import io
import json
import os
import sys
import unittest
from unittest.mock import patch

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import mcp_search


class TestMCPSearch(unittest.TestCase):
    @patch("web_search_engine.format_search_results_markdown", return_value="### Web Search Results")
    @patch("web_search_engine.search", return_value=[{"title": "T", "url": "https://a.com"}])
    def test_handle_tool_call_web_search(self, mock_search, mock_format):
        result = mcp_search.handle_tool_call(
            "web_search", {"query": "kotlin", "max_results": 3, "engine": "google"}
        )
        mock_search.assert_called_once_with("kotlin", max_results=3, engine="google")
        mock_format.assert_called_once_with("kotlin", [{"title": "T", "url": "https://a.com"}])
        self.assertEqual(result, [{"type": "text", "text": "### Web Search Results"}])

    @patch("web_search_engine.fetch_page_text", return_value="page_content")
    def test_handle_tool_call_fetch_web_page(self, mock_fetch):
        result = mcp_search.handle_tool_call(
            "fetch_web_page", {"url": "https://example.com", "max_chars": 500}
        )
        mock_fetch.assert_called_once_with("https://example.com", max_chars=500)
        self.assertEqual(result, [{"type": "text", "text": "page_content"}])

    def test_handle_tool_call_unknown_tool(self):
        result = mcp_search.handle_tool_call("unknown_tool", {})
        self.assertEqual(result, [{"type": "text", "text": "Unknown tool: unknown_tool"}])

    @patch("web_search_engine.search", side_effect=RuntimeError("search failed"))
    def test_handle_tool_call_exception(self, _mock_search):
        result = mcp_search.handle_tool_call("web_search", {"query": "test"})
        self.assertEqual(
            result, [{"type": "text", "text": "Error executing tool web_search: search failed"}]
        )

    @patch("mcp_search.handle_tool_call", return_value=[{"type": "text", "text": "mocked result"}])
    def test_main_jsonrpc_loop(self, mock_handle):
        requests = "\n".join([
            json.dumps({"jsonrpc": "2.0", "id": 1, "method": "initialize"}),
            json.dumps({"jsonrpc": "2.0", "method": "notifications/initialized"}),
            json.dumps({"jsonrpc": "2.0", "id": 2, "method": "tools/list"}),
            json.dumps({
                "jsonrpc": "2.0",
                "id": 3,
                "method": "tools/call",
                "params": {"name": "web_search", "arguments": {"query": "test"}},
            }),
            json.dumps({"jsonrpc": "2.0", "id": 4, "method": "ping"}),
            "{invalid json",
            json.dumps({"jsonrpc": "2.0", "id": 5, "method": "unknown_method"}),
        ]) + "\n"

        fake_stdout = io.StringIO()
        with patch.object(sys, "stdin", io.StringIO(requests)), \
             patch.object(sys, "stdout", fake_stdout):
            mcp_search.main()

        responses = [json.loads(line) for line in fake_stdout.getvalue().strip().splitlines()]
        self.assertEqual(len(responses), 5)
        self.assertEqual(responses[0]["result"]["serverInfo"]["name"], "web-search-mcp")
        self.assertEqual(responses[1]["result"]["tools"], mcp_search.TOOLS)
        self.assertEqual(responses[2]["result"]["content"], [{"type": "text", "text": "mocked result"}])
        mock_handle.assert_called_once_with("web_search", {"query": "test"})
        self.assertEqual(responses[3], {"jsonrpc": "2.0", "id": 4, "result": {}})
        self.assertEqual(responses[4]["error"]["code"], -32601)


if __name__ == "__main__":
    unittest.main()
