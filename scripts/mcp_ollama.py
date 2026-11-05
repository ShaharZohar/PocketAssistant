#!/usr/bin/env python3
"""
mcp_ollama.py - Lightweight, high-performance stdio Model Context Protocol (MCP) server for local Ollama.
Connects Claude Code directly to local neural models (qwen2.5:7b, gemma4:31b) with zero external dependencies.
"""

import sys
import os
import json
import urllib.request
import urllib.error

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import web_search_engine

OLLAMA_BASE_URL = "http://127.0.0.1:11434"

TOOLS = [
    {
        "name": "ollama_generate",
        "description": "Generate text using a local Ollama model (e.g. qwen2.5:7b, gemma4:31b). Runs 100% offline on your device.",
        "inputSchema": {
            "type": "object",
            "properties": {
                "prompt": {"type": "string", "description": "The prompt or code instructions to send to the local model"},
                "model": {"type": "string", "description": "Ollama model name (default: qwen2.5:7b)", "default": "qwen2.5:7b"},
                "system": {"type": "string", "description": "Optional system prompt"}
            },
            "required": ["prompt"]
        }
    },
    {
        "name": "ollama_chat",
        "description": "Send a chat conversation to a local Ollama model with full role history.",
        "inputSchema": {
            "type": "object",
            "properties": {
                "messages": {
                    "type": "array",
                    "description": "List of message objects with 'role' ('user'/'assistant'/'system') and 'content'",
                    "items": {
                        "type": "object",
                        "properties": {
                            "role": {"type": "string"},
                            "content": {"type": "string"}
                        },
                        "required": ["role", "content"]
                    }
                },
                "model": {"type": "string", "description": "Ollama model name (default: qwen2.5:7b)", "default": "qwen2.5:7b"}
            },
            "required": ["messages"]
        }
    },
    {
        "name": "ollama_list_models",
        "description": "List all installed local models in Ollama.",
        "inputSchema": {
            "type": "object",
            "properties": {}
        }
    },
    {
        "name": "ollama_web_search",
        "description": "Perform Google & Web search to ground Ollama models with live facts, documentation, or news.",
        "inputSchema": {
            "type": "object",
            "properties": {
                "query": {"type": "string", "description": "Search query terms"},
                "max_results": {"type": "number", "description": "Max results (default 5)", "default": 5}
            },
            "required": ["query"]
        }
    },
    {
        "name": "ollama_web_fetch",
        "description": "Fetch text content from a web page URL for Ollama models.",
        "inputSchema": {
            "type": "object",
            "properties": {
                "url": {"type": "string", "description": "URL to fetch"},
                "max_chars": {"type": "number", "description": "Max characters (default 3000)", "default": 3000}
            },
            "required": ["url"]
        }
    }
]

def call_ollama(endpoint, data=None):
    url = f"{OLLAMA_BASE_URL}{endpoint}"
    opener = urllib.request.build_opener(urllib.request.ProxyHandler({}))
    if data is not None:
        payload = json.dumps(data).encode("utf-8")
        req = urllib.request.Request(url, data=payload, headers={"Content-Type": "application/json"})
    else:
        req = urllib.request.Request(url)
    with opener.open(req, timeout=120) as resp:
        return json.loads(resp.read().decode("utf-8"))

def handle_tool_call(name, arguments):
    try:
        if name == "ollama_generate":
            prompt = arguments.get("prompt", "")
            model = arguments.get("model", "qwen2.5:7b")
            body = {"model": model, "prompt": prompt, "stream": False}
            if "system" in arguments:
                body["system"] = arguments["system"]
            res = call_ollama("/api/generate", body)
            text = res.get("response", "")
            return [{"type": "text", "text": text}]

        elif name == "ollama_chat":
            messages = arguments.get("messages", [])
            model = arguments.get("model", "qwen2.5:7b")
            body = {"model": model, "messages": messages, "stream": False}
            res = call_ollama("/api/chat", body)
            msg = res.get("message", {}).get("content", "")
            return [{"type": "text", "text": msg}]

        elif name == "ollama_list_models":
            res = call_ollama("/api/tags")
            models = [m.get("name") for m in res.get("models", [])]
            return [{"type": "text", "text": f"Installed models: {', '.join(models)}"}]

        elif name == "ollama_web_search":
            query = arguments.get("query", "")
            max_results = int(arguments.get("max_results", 5))
            results = web_search_engine.search(query, max_results=max_results)
            formatted = web_search_engine.format_search_results_markdown(query, results)
            return [{"type": "text", "text": formatted}]

        elif name == "ollama_web_fetch":
            url = arguments.get("url", "")
            max_chars = int(arguments.get("max_chars", 3000))
            text = web_search_engine.fetch_page_text(url, max_chars=max_chars)
            return [{"type": "text", "text": text}]

        else:
            return [{"type": "text", "text": f"Unknown tool: {name}"}]
    except Exception as e:
        return [{"type": "text", "text": f"Error calling Ollama: {e}"}]

def main():
    while True:
        line = sys.stdin.readline()
        if not line:
            break
        line = line.strip()
        if not line:
            continue
        try:
            req = json.loads(line)
        except Exception:
            continue

        req_id = req.get("id")
        method = req.get("method")
        params = req.get("params", {})

        if method == "initialize":
            resp = {
                "jsonrpc": "2.0",
                "id": req_id,
                "result": {
                    "protocolVersion": "2024-11-05",
                    "capabilities": {
                        "tools": {}
                    },
                    "serverInfo": {
                        "name": "ollama-mcp",
                        "version": "1.0.0"
                    }
                }
            }
            sys.stdout.write(json.dumps(resp) + "\n")
            sys.stdout.flush()

        elif method == "notifications/initialized":
            # Client notification, no reply
            pass

        elif method == "tools/list":
            resp = {
                "jsonrpc": "2.0",
                "id": req_id,
                "result": {
                    "tools": TOOLS
                }
            }
            sys.stdout.write(json.dumps(resp) + "\n")
            sys.stdout.flush()

        elif method == "tools/call":
            tool_name = params.get("name")
            arguments = params.get("arguments", {})
            content = handle_tool_call(tool_name, arguments)
            resp = {
                "jsonrpc": "2.0",
                "id": req_id,
                "result": {
                    "content": content
                }
            }
            sys.stdout.write(json.dumps(resp) + "\n")
            sys.stdout.flush()

        elif method == "ping":
            resp = {
                "jsonrpc": "2.0",
                "id": req_id,
                "result": {}
            }
            sys.stdout.write(json.dumps(resp) + "\n")
            sys.stdout.flush()

        elif req_id is not None:
            # Unsupported method response
            resp = {
                "jsonrpc": "2.0",
                "id": req_id,
                "error": {
                    "code": -32601,
                    "message": f"Method not found: {method}"
                }
            }
            sys.stdout.write(json.dumps(resp) + "\n")
            sys.stdout.flush()

if __name__ == "__main__":
    main()
