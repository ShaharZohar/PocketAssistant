#!/usr/bin/env python3
"""
mcp_search.py - Lightweight stdio Model Context Protocol (MCP) server for Web & Google Search.
Enables Claude Code and autonomous agents to search Google/DuckDuckGo and fetch web pages.
"""

import sys
import os
import json

# Ensure scripts directory is in path
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import web_search_engine

TOOLS = [
    {
        "name": "web_search",
        "description": "Search Google and the web for live facts, current news, documentation, or recent real-world information. Returns top results with titles, URLs, and snippets.",
        "inputSchema": {
            "type": "object",
            "properties": {
                "query": {
                    "type": "string",
                    "description": "Search query terms to find on the web, e.g. 'latest Android release' or 'FastAPI 0.115 features'"
                },
                "max_results": {
                    "type": "number",
                    "description": "Maximum number of results to return (1-10, default 5)",
                    "default": 5
                },
                "engine": {
                    "type": "string",
                    "description": "Search engine preference: 'auto', 'google', or 'duckduckgo' (default 'auto')",
                    "default": "auto"
                }
            },
            "required": ["query"]
        }
    },
    {
        "name": "fetch_web_page",
        "description": "Fetch and extract clean plain text from a specific web page URL.",
        "inputSchema": {
            "type": "object",
            "properties": {
                "url": {
                    "type": "string",
                    "description": "The full HTTP/HTTPS URL of the web page to fetch"
                },
                "max_chars": {
                    "type": "number",
                    "description": "Maximum characters to return (default 3000)",
                    "default": 3000
                }
            },
            "required": ["url"]
        }
    }
]

def handle_tool_call(name, arguments):
    try:
        if name == "web_search":
            query = arguments.get("query", "")
            max_results = int(arguments.get("max_results", 5))
            engine = arguments.get("engine", "auto")
            results = web_search_engine.search(query, max_results=max_results, engine=engine)
            formatted = web_search_engine.format_search_results_markdown(query, results)
            return [{"type": "text", "text": formatted}]

        elif name == "fetch_web_page":
            url = arguments.get("url", "")
            max_chars = int(arguments.get("max_chars", 3000))
            text = web_search_engine.fetch_page_text(url, max_chars=max_chars)
            return [{"type": "text", "text": text}]

        else:
            return [{"type": "text", "text": f"Unknown tool: {name}"}]
    except Exception as e:
        return [{"type": "text", "text": f"Error executing tool {name}: {e}"}]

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
                        "name": "web-search-mcp",
                        "version": "1.0.0"
                    }
                }
            }
            sys.stdout.write(json.dumps(resp) + "\n")
            sys.stdout.flush()

        elif method == "notifications/initialized":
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

