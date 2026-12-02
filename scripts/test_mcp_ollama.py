#!/usr/bin/env python3
"""Unit tests for scripts/mcp_ollama.py (drafted via local Ollama qwen2.5:7b, reviewed by Gemini)."""

import io
import json
import os
import sys
import unittest
from unittest.mock import MagicMock, patch

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import mcp_ollama


class TestMCPOllama(unittest.TestCase):
    @patch("urllib.request.build_opener")
    def test_call_ollama_get_and_post(self, mock_build_opener):
        mock_resp = MagicMock()
        mock_resp.read.return_value = b'{"models": [{"name": "qwen2.5:7b"}]}'
        mock_build_opener.return_value.open.return_value.__enter__.return_value = mock_resp

        res_get = mcp_ollama.call_ollama("/api/tags")
        self.assertEqual(res_get, {"models": [{"name": "qwen2.5:7b"}]})
        req_get = mock_build_opener.return_value.open.call_args[0][0]
        self.assertEqual(req_get.full_url, f"{mcp_ollama.OLLAMA_BASE_URL}/api/tags")
        self.assertIsNone(req_get.data)

        mock_resp.read.return_value = b'{"response": "ok"}'
        res_post = mcp_ollama.call_ollama("/api/generate", data={"model": "qwen2.5:7b", "prompt": "hi"})
        self.assertEqual(res_post, {"response": "ok"})
        req_post = mock_build_opener.return_value.open.call_args[0][0]
        self.assertEqual(json.loads(req_post.data.decode("utf-8")), {"model": "qwen2.5:7b", "prompt": "hi"})

    @patch("mcp_ollama.call_ollama")
    def test_handle_tool_call_ollama_tools(self, mock_call):
        mock_call.return_value = {"response": "generated"}
        res = mcp_ollama.handle_tool_call("ollama_generate", {"prompt": "hi", "system": "sys"})
        self.assertEqual(res, [{"type": "text", "text": "generated"}])
        mock_call.assert_called_with(
            "/api/generate", {"model": "qwen2.5:7b", "prompt": "hi", "stream": False, "system": "sys"}
        )

        mock_call.return_value = {"message": {"content": "chat reply"}}
        res = mcp_ollama.handle_tool_call("ollama_chat", {"messages": [{"role": "user", "content": "hi"}]})
        self.assertEqual(res, [{"type": "text", "text": "chat reply"}])

        mock_call.return_value = {"models": [{"name": "qwen2.5:7b"}, {"name": "gemma4:31b"}]}
        res = mcp_ollama.handle_tool_call("ollama_list_models", {})
        self.assertEqual(res, [{"type": "text", "text": "Installed models: qwen2.5:7b, gemma4:31b"}])

    @patch("web_search_engine.format_search_results_markdown", return_value="md")
    @patch("web_search_engine.search", return_value=[])
    @patch("web_search_engine.fetch_page_text", return_value="page text")
    def test_handle_tool_call_web_tools(self, mock_fetch, mock_search, mock_fmt):
        res_search = mcp_ollama.handle_tool_call("ollama_web_search", {"query": "test", "max_results": 3})
        self.assertEqual(res_search, [{"type": "text", "text": "md"}])
        mock_search.assert_called_once_with("test", max_results=3)

        res_fetch = mcp_ollama.handle_tool_call("ollama_web_fetch", {"url": "https://a.com", "max_chars": 500})
        self.assertEqual(res_fetch, [{"type": "text", "text": "page text"}])
        mock_fetch.assert_called_once_with("https://a.com", max_chars=500)

    def test_handle_tool_call_unknown_and_exception(self):
        self.assertEqual(
            mcp_ollama.handle_tool_call("bad_tool", {}),
            [{"type": "text", "text": "Unknown tool: bad_tool"}],
        )
        with patch("mcp_ollama.call_ollama", side_effect=RuntimeError("conn error")):
            self.assertEqual(
                mcp_ollama.handle_tool_call("ollama_generate", {"prompt": "hi"}),
                [{"type": "text", "text": "Error calling Ollama: conn error"}],
            )

    @patch("mcp_ollama.handle_tool_call", return_value=[{"type": "text", "text": "ok"}])
    def test_main_jsonrpc_loop(self, mock_handle):
        requests = "\n".join([
            json.dumps({"jsonrpc": "2.0", "id": 1, "method": "initialize"}),
            json.dumps({"jsonrpc": "2.0", "method": "notifications/initialized"}),
            json.dumps({"jsonrpc": "2.0", "id": 2, "method": "tools/list"}),
            json.dumps({
                "jsonrpc": "2.0",
                "id": 3,
                "method": "tools/call",
                "params": {"name": "ollama_list_models", "arguments": {}},
            }),
            json.dumps({"jsonrpc": "2.0", "id": 4, "method": "ping"}),
            "not json",
            json.dumps({"jsonrpc": "2.0", "id": 5, "method": "unknown"}),
        ]) + "\n"

        fake_stdout = io.StringIO()
        with patch.object(sys, "stdin", io.StringIO(requests)), \
             patch.object(sys, "stdout", fake_stdout):
            mcp_ollama.main()

        responses = [json.loads(line) for line in fake_stdout.getvalue().strip().splitlines()]
        self.assertEqual(len(responses), 5)
        self.assertEqual(responses[0]["result"]["serverInfo"]["name"], "ollama-mcp")
        self.assertEqual(responses[1]["result"]["tools"], mcp_ollama.TOOLS)
        self.assertEqual(responses[2]["result"]["content"], [{"type": "text", "text": "ok"}])
        mock_handle.assert_called_once_with("ollama_list_models", {})
        self.assertEqual(responses[3], {"jsonrpc": "2.0", "id": 4, "result": {}})
        self.assertEqual(responses[4]["error"]["code"], -32601)


if __name__ == "__main__":
    unittest.main()
