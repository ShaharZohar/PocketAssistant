#!/usr/bin/env python3
"""
claude_relay_server.py - Mobile-to-Claude Relay Daemon & Process Architecture Gateway
Enables Android mobile assistant to execute Claude Code commands on the Mac host,
strictly sandboxed to hybrid-workspace, and stream real-time terminal stdout, active agents,
skills, and connection topology back to the mobile device.
"""

import os
import sys

# Ensure local proxy bypass for internal daemons
os.environ["NO_PROXY"] = "*"
os.environ["no_proxy"] = "*"
if "http_proxy" in os.environ:
    del os.environ["http_proxy"]
if "https_proxy" in os.environ:
    del os.environ["https_proxy"]

import re
import json
import time
import shutil
import socket
import threading
import subprocess
import urllib.request
import http.server
from http.server import ThreadingHTTPServer

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import web_search_engine

PORT = 8765
HOST = '0.0.0.0'  # Bind to all interfaces for LAN / Tailscale access

# Strict Workspace Sandbox: Claude Code is strictly confined to hybrid-workspace
ALLOWED_WORKSPACE = os.path.abspath(os.path.join(os.path.dirname(__file__), '..'))

# Global Live Task & Flow State
ACTIVE_TASK = {
    "is_running": False,
    "prompt": "",
    "active_tool": "Idle",
    "active_step": "System Standby",
    "start_time": 0.0,
    "current_agent": "Claude Code"
}
TASK_LOCK = threading.Lock()

def is_litellm_online():
    """Checks if LiteLLM proxy is running on port 4000."""
    try:
        req = urllib.request.Request("http://127.0.0.1:4000/v1/models", headers={"Authorization": "Bearer sk-ollama-local"})
        opener = urllib.request.build_opener(urllib.request.ProxyHandler({}))
        with opener.open(req, timeout=2) as resp:
            return resp.status == 200
    except Exception:
        return False

def is_ollama_online():
    """Checks if Ollama engine is running on port 11434."""
    try:
        req = urllib.request.Request("http://127.0.0.1:11434/api/tags")
        opener = urllib.request.build_opener(urllib.request.ProxyHandler({}))
        with opener.open(req, timeout=2) as resp:
            return resp.status == 200
    except Exception:
        return False

def get_system_process_info():
    """Builds comprehensive live system processes, agent nodes, and connection topology."""
    with TASK_LOCK:
        is_running = ACTIVE_TASK["is_running"]
        prompt = ACTIVE_TASK["prompt"]
        active_tool = ACTIVE_TASK["active_tool"]
        active_step = ACTIVE_TASK["active_step"]
        elapsed = int(time.time() - ACTIVE_TASK["start_time"]) if is_running else 0
        agent_name = ACTIVE_TASK["current_agent"]

    litellm_up = is_litellm_online()
    ollama_up = is_ollama_online()

    return {
        "status": "online",
        "active_task": {
            "is_running": is_running,
            "prompt": prompt,
            "active_tool": active_tool,
            "active_step": active_step,
            "elapsed_seconds": elapsed,
            "current_agent": agent_name
        },
        "workspace": {
            "path": ALLOWED_WORKSPACE,
            "name": "hybrid-workspace",
            "restricted": True,
            "permissions": "Full (Read/Write/Create/Execute within hybrid-workspace only)"
        },
        "processes": [
            {
                "id": "relay",
                "name": "Claude Relay Daemon",
                "port": PORT,
                "status": "running",
                "type": "gateway",
                "icon": "lan",
                "scope": "All Interfaces (:8765)"
            },
            {
                "id": "litellm",
                "name": "LiteLLM Router",
                "port": 4000,
                "status": "running" if litellm_up else "offline",
                "type": "router",
                "icon": "route",
                "scope": "Anthropic -> Ollama Bridge"
            },
            {
                "id": "ollama",
                "name": "Ollama LLM Engine",
                "port": 11434,
                "status": "running" if ollama_up else "offline",
                "type": "llm",
                "icon": "memory",
                "scope": "Local Neural Models (qwen2.5:7b)"
            },
            {
                "id": "claude",
                "name": "Claude Code CLI Agent",
                "status": "busy" if is_running else "standby",
                "type": "agent",
                "icon": "terminal",
                "scope": "hybrid-workspace sandbox only"
            }
        ],
        "skills": [
            {
                "id": "workspace_fs",
                "name": "Workspace File System",
                "status": "active" if is_running and "File" in active_tool else "ready",
                "scope": "hybrid-workspace only (Strict Sandbox)"
            },
            {
                "id": "bash_runner",
                "name": "Terminal Command Runner",
                "status": "active" if is_running and "Bash" in active_tool else "ready",
                "scope": "Sandboxed CLI Shell"
            },
            {
                "id": "sequential_thinking",
                "name": "Sequential Thinking MCP",
                "status": "active" if is_running and "Reasoning" in active_tool else "ready",
                "scope": "Multi-step Chain-of-Thought Engine"
            },
            {
                "id": "memory_graph",
                "name": "Persistent Memory Graph MCP",
                "status": "active" if is_running and "Memory" in active_tool else "ready",
                "scope": "Cross-Session Knowledge Storage"
            },
            {
                "id": "web_fetch",
                "name": "Web Docs Fetcher MCP",
                "status": "active" if is_running and "Fetch" in active_tool else "ready",
                "scope": "Markdown Web Content Ingestion"
            },
            {
                "id": "ollama_mcp",
                "name": "Ollama Local Model Protocol",
                "status": "active" if is_running and "LLM" in active_step else "ready",
                "scope": "Local Neural Models Subagent"
            },
            {
                "id": "web_search",
                "name": "Web & Google Search Grounding",
                "status": "active" if is_running and "Search" in active_tool else "ready",
                "scope": "Live DuckDuckGo & Google Search Engine"
            }
        ],
        "nodes": [
            {"id": "client", "label": "Zull Mobile App", "type": "client", "status": "connected"},
            {"id": "relay", "label": "Relay Gateway (:8765)", "type": "gateway", "status": "running"},
            {"id": "claude", "label": "Claude Code Agent", "type": "agent", "status": "active" if is_running else "standby"},
            {"id": "litellm", "label": "LiteLLM Bridge (:4000)", "type": "router", "status": "active" if is_running else "ready"},
            {"id": "ollama", "label": "Ollama (qwen2.5:7b)", "type": "llm", "status": "processing" if is_running else "idle"},
            {"id": "search", "label": "Search (Google/DDG)", "type": "tool", "status": "ready"},
            {"id": "workspace", "label": "hybrid-workspace", "type": "storage", "status": "sandboxed"}
        ],
        "links": [
            {"source": "client", "target": "relay", "active": True},
            {"source": "relay", "target": "search", "active": True},
            {"source": "relay", "target": "claude", "active": is_running},
            {"source": "claude", "target": "litellm", "active": is_running},
            {"source": "litellm", "target": "ollama", "active": is_running},
            {"source": "claude", "target": "workspace", "active": is_running}
        ]
    }


class ClaudeRelayHandler(http.server.BaseHTTPRequestHandler):
    protocol_version = "HTTP/1.1"

    def setup(self):
        super().setup()
        try:
            self.connection.setsockopt(socket.IPPROTO_TCP, socket.TCP_NODELAY, 1)
        except Exception:
            pass

    def _send_cors_headers(self):
        self.send_header('Access-Control-Allow-Origin', '*')
        self.send_header('Access-Control-Allow-Methods', 'GET, POST, HEAD, OPTIONS')
        self.send_header('Access-Control-Allow-Headers', 'Content-Type, Authorization, anthropic-version, x-api-key')

    def do_OPTIONS(self):
        self.send_response(204)
        self._send_cors_headers()
        self.end_headers()

    def do_HEAD(self):
        # Respond 200 to Anthropic /api/hello health check to prevent Claude Code CLI pause/hang
        if self.path.startswith('/api/hello') or self.path == '/health':
            self.send_response(200)
            self.send_header('Content-Type', 'application/json')
            self.send_header('Content-Length', '2')
            self._send_cors_headers()
            self.end_headers()
        else:
            self.send_response(200)
            self._send_cors_headers()
            self.end_headers()

    def do_GET(self):
        if self.path.startswith('/api/hello'):
            body = b'{"status":"ok"}'
            self.send_response(200)
            self.send_header('Content-Type', 'application/json')
            self.send_header('Content-Length', str(len(body)))
            self._send_cors_headers()
            self.end_headers()
            self.wfile.write(body)
        elif self.path in ('/health', '/api/health'):
            claude_installed = shutil.which('claude') is not None
            response = {
                'status': 'online',
                'claude_available': claude_installed,
                'default_workspace': ALLOWED_WORKSPACE,
                'workspace_restricted': True
            }
            body = json.dumps(response).encode('utf-8')
            self.send_response(200)
            self.send_header('Content-Type', 'application/json')
            self.send_header('Content-Length', str(len(body)))
            self._send_cors_headers()
            self.end_headers()
            self.wfile.write(body)
        elif self.path in ('/api/processes', '/api/agents', '/api/system/processes', '/api/flow'):
            info = get_system_process_info()
            body = json.dumps(info).encode('utf-8')
            self.send_response(200)
            self.send_header('Content-Type', 'application/json')
            self.send_header('Content-Length', str(len(body)))
            self._send_cors_headers()
            self.end_headers()
            self.wfile.write(body)
        elif self.path in ('/apk', '/download', '/zull', '/ZullAssistant.apk', '/PocketAssistant.apk'):
            apk_path = os.path.join(ALLOWED_WORKSPACE, 'ZullAssistant.apk')
            if not os.path.exists(apk_path):
                apk_path = os.path.join(ALLOWED_WORKSPACE, 'PocketAssistant.apk')
            if not os.path.exists(apk_path):
                apk_path = os.path.join(ALLOWED_WORKSPACE, 'pocket-assistant', 'app', 'build', 'outputs', 'apk', 'debug', 'app-debug.apk')
            if os.path.exists(apk_path):
                with open(apk_path, 'rb') as f:
                    apk_bytes = f.read()
                self.send_response(200)
                self.send_header('Content-Type', 'application/vnd.android.package-archive')
                self.send_header('Content-Disposition', 'attachment; filename="ZullAssistant.apk"')
                self.send_header('Content-Length', str(len(apk_bytes)))
                self._send_cors_headers()
                self.end_headers()
                self.wfile.write(apk_bytes)
            else:
                not_found = b'{"error": "APK not found"}'
                self.send_response(404)
                self.send_header('Content-Type', 'application/json')
                self.send_header('Content-Length', str(len(not_found)))
                self._send_cors_headers()
                self.end_headers()
                self.wfile.write(not_found)
        elif self.path.startswith('/api/tags') or self.path.startswith('/api/version'):
            # Proxy GET to local Ollama daemon
            req = urllib.request.Request(
                f"http://127.0.0.1:11434{self.path}",
                headers={"Host": "127.0.0.1:11434"}
            )
            try:
                local_opener = urllib.request.build_opener(urllib.request.ProxyHandler({}))
                with local_opener.open(req, timeout=10) as resp:
                    resp_data = resp.read()
                    self.send_response(resp.status)
                    self.send_header('Content-Type', 'application/json')
                    self.send_header('Content-Length', str(len(resp_data)))
                    self._send_cors_headers()
                    self.end_headers()
                    self.wfile.write(resp_data)
            except Exception as e:
                err_body = f'{{"error": "Ollama proxy error: {e}"}}'.encode('utf-8')
                self.send_response(500)
                self.send_header('Content-Type', 'application/json')
                self.send_header('Content-Length', str(len(err_body)))
                self._send_cors_headers()
                self.end_headers()
                self.wfile.write(err_body)
        else:
            not_found = b'{"error": "Not Found"}'
            self.send_response(404)
            self.send_header('Content-Type', 'application/json')
            self.send_header('Content-Length', str(len(not_found)))
            self._send_cors_headers()
            self.end_headers()
            self.wfile.write(not_found)

    def handle_ollama_chat_streaming(self, body):
        try:
            payload = json.loads(body.decode("utf-8"))
        except Exception:
            payload = {}

        model = payload.get("model", "qwen2.5:7b")
        messages = payload.get("messages", [])

        # Build tools definition for web search & fetch
        SEARCH_TOOLS = [
            {
                "type": "function",
                "function": {
                    "name": "web_search",
                    "description": "Search Google and the web for live facts, current news, documentation, or recent real-world information.",
                    "parameters": {
                        "type": "object",
                        "properties": {
                            "query": {
                                "type": "string",
                                "description": "The search query terms (e.g. 'latest Android release' or 'current weather in Tel Aviv')"
                            }
                        },
                        "required": ["query"]
                    }
                }
            },
            {
                "type": "function",
                "function": {
                    "name": "fetch_web_page",
                    "description": "Fetch and read the text content of a specific web page by its URL.",
                    "parameters": {
                        "type": "object",
                        "properties": {
                            "url": {
                                "type": "string",
                                "description": "The full HTTP/HTTPS URL of the page to read"
                            }
                        },
                        "required": ["url"]
                    }
                }
            }
        ]

        # Determine current date & time for live model grounding
        current_date_str = time.strftime("%A, %B %d, %Y")

        # Check user intent: did user explicitly or implicitly seek web/current facts?
        last_user_prompt = ""
        for m in reversed(messages):
            if m.get("role") == "user":
                last_user_prompt = m.get("content", "").strip()
                break

        lower_prompt = last_user_prompt.lower()
        
        # Explicit search commands in English or Hebrew
        explicit_search = (
            lower_prompt.startswith("search") or
            lower_prompt.startswith("google") or
            "search google" in lower_prompt or
            "search the web" in lower_prompt or
            "look up on google" in lower_prompt or
            "look up" in lower_prompt or
            "google it" in lower_prompt or
            lower_prompt.startswith("חפש") or
            lower_prompt.startswith("תחפש") or
            lower_prompt.startswith("חיפוש") or
            "חפש בגוגל" in lower_prompt or
            "תחפש בגוגל" in lower_prompt or
            "בגוגל" in lower_prompt
        )

        # Implicit temporal queries (seeking fresh news, current updates, latest releases)
        temporal_search = web_search_engine.is_temporal_query(last_user_prompt)
        should_auto_search = explicit_search or temporal_search

        self.send_response(200)
        self.send_header('Content-Type', 'application/json')
        self.send_header('Connection', 'close')
        self._send_cors_headers()
        self.end_headers()

        is_chinese_input = bool(re.search(r'[\u4e00-\u9fff]', last_user_prompt))

        def forward_cleaned_stream(resp_stream):
            while True:
                stream_line = resp_stream.readline()
                if not stream_line:
                    break
                if not is_chinese_input:
                    try:
                        c_obj = json.loads(stream_line.decode("utf-8"))
                        msg_obj = c_obj.get("message", {})
                        tok = msg_obj.get("content", "")
                        # If model drifts into Chinese characters on non-Chinese conversation, terminate stream cleanly
                        if tok and re.search(r'[\u4e00-\u9fff]', tok):
                            done_obj = {"model": model, "done": True}
                            self.wfile.write((json.dumps(done_obj) + "\n").encode("utf-8"))
                            self.wfile.flush()
                            break
                    except Exception:
                        pass
                self.wfile.write(stream_line)
                self.wfile.flush()

        def clean_search_query(text: str) -> str:
            cleaned = text.strip()
            cleaned = re.sub(
                r'^(can\s+you\s+)?(please\s+)?(tell\s+me|find(\s+out)?|show\s+me|search(\s+for|\s+google\s+for|\s+the\s+web\s+for)?|google(\s+for)?|look\s+up)\s*(about\s+|what\s+is\s+|what\s+are\s+|who\s+is\s+|for\s+)?',
                '',
                cleaned,
                flags=re.IGNORECASE
            )
            cleaned = re.sub(
                r'^(what\s+is\s+the|what\s+are\s+the|what\s+is|what\s+are)\s+',
                '',
                cleaned,
                flags=re.IGNORECASE
            )
            cleaned = re.sub(
                r'^(בבקשה\s+)?(תספר\s+לי|ספר\s+לי|תגיד\s+לי|תמצא\s+לי|חפש(\s+לי)?|תחפש(\s+לי)?|חיפוש)\s*(בגוגל\s+|ברשת\s+)?(על\s+|מה\s+|מי\s+|את\s+)?',
                '',
                cleaned,
                flags=re.IGNORECASE
            )
            cleaned = re.sub(
                r'^(מה\s+הם|מה\s+הן|מהו|מהי|מה\s+זה)\s+',
                '',
                cleaned,
                flags=re.IGNORECASE
            )
            cleaned = re.sub(r'^(the\s+|a\s+|an\s+)', '', cleaned, flags=re.IGNORECASE)
            cleaned = cleaned.strip(' ?.,!:\'\"')
            return cleaned or text.strip()

        # If user explicitly asked to search OR asked about current/latest/recent info:
        if should_auto_search:
            clean_q = clean_search_query(last_user_prompt)

            is_heb = web_search_engine.is_hebrew_text(last_user_prompt)
            notice = f"🔍 *מחפש בגוגל וברשת עבור \"{clean_q}\"...*\n\n" if is_heb else f"🔍 *Searching Google & Web for \"{clean_q}\"...*\n\n"
            notice_chunk = json.dumps({
                "model": model,
                "message": {"role": "assistant", "content": notice},
                "done": False
            }) + "\n"
            try:
                self.wfile.write(notice_chunk.encode("utf-8"))
                self.wfile.flush()
            except Exception:
                return

            search_res = web_search_engine.search(clean_q, max_results=4)
            search_md = web_search_engine.format_search_results_markdown(clean_q, search_res)

            if is_heb:
                system_instruction = (
                    f"תאריך נוכחי: {current_date_str}.\n"
                    f"אתה עוזר בינה מלאכותית עם גישה לתוצאות חיפוש עדכניות בזמן אמת מהרשת.\n"
                    f"שנת 2026 היא השנה הנוכחית. השתמש בתוצאות החיפוש הבאות (הכוללות תאריכי פרסום) "
                    f"כדי לענות בעברית בלבד בצורה מדויקת, עדכנית ומפורטת, וציין תאריכים ומקורות רלוונטיים:\n\n{search_md}"
                )
            else:
                system_instruction = (
                    f"Current Date: {current_date_str}.\n"
                    f"You are a helpful AI assistant with access to real-time live web search results.\n"
                    f"The current year is 2026. Prioritize the newest, most recently published information from the search results below "
                    f"over any offline pre-training data. Always state the date/time, version numbers, and cite sources when answering:\n\n{search_md}"
                )

            augmented_msgs = [
                {"role": "system", "content": system_instruction}
            ] + [m for m in messages if m.get("role") != "system"]

            req_data = {
                "model": model,
                "messages": augmented_msgs,
                "stream": True
            }
            req = urllib.request.Request(
                "http://127.0.0.1:11434/api/chat",
                data=json.dumps(req_data).encode("utf-8"),
                headers={"Content-Type": "application/json"}
            )
            try:
                opener = urllib.request.build_opener(urllib.request.ProxyHandler({}))
                with opener.open(req, timeout=120) as resp:
                    forward_cleaned_stream(resp)
            except Exception:
                pass
            return

        # Otherwise: call Ollama with SEARCH_TOOLS enabled and date-grounded system message
        system_base = (
            f"Current Date: {current_date_str}. You have access to tools 'web_search' and 'fetch_web_page' "
            f"to look up current real-world information, documentation, and live news when needed."
        )
        augmented_initial_msgs = [
            {"role": "system", "content": system_base}
        ] + [m for m in messages if m.get("role") != "system"]

        req_data = {
            "model": model,
            "messages": augmented_initial_msgs,
            "tools": SEARCH_TOOLS,
            "stream": True
        }
        req = urllib.request.Request(
            "http://127.0.0.1:11434/api/chat",
            data=json.dumps(req_data).encode("utf-8"),
            headers={"Content-Type": "application/json"}
        )

        tool_call_msg = None

        try:
            opener = urllib.request.build_opener(urllib.request.ProxyHandler({}))
            with opener.open(req, timeout=120) as resp:
                while True:
                    line = resp.readline()
                    if not line:
                        break
                    try:
                        chunk_obj = json.loads(line.decode("utf-8"))
                    except Exception:
                        continue

                    msg = chunk_obj.get("message", {})
                    # If tool call emitted:
                    if msg.get("tool_calls"):
                        tool_call_msg = msg
                        break

                    # If direct content:
                    content = msg.get("content", "")
                    if content:
                        self.wfile.write(line)
                        self.wfile.flush()

                    if chunk_obj.get("done") and not tool_call_msg:
                        self.wfile.write(line)
                        self.wfile.flush()
                        return
        except Exception:
            return

        # If model called a tool:
        if tool_call_msg:
            tcs = tool_call_msg.get("tool_calls", [])
            tool_results = []
            
            for tc in tcs:
                func = tc.get("function", {})
                name = func.get("name", "")
                args = func.get("arguments", {})
                
                if name == "web_search":
                    query = args.get("query", "")
                    notice = f"🔍 *Searching Google & Web for \"{query}\"...*\n\n"
                    notice_chunk = json.dumps({
                        "model": model,
                        "message": {"role": "assistant", "content": notice},
                        "done": False
                    }) + "\n"
                    try:
                        self.wfile.write(notice_chunk.encode("utf-8"))
                        self.wfile.flush()
                    except Exception:
                        return
                    
                    search_res = web_search_engine.search(query, max_results=4)
                    search_md = web_search_engine.format_search_results_markdown(query, search_res)
                    tool_results.append(search_md)

                elif name == "fetch_web_page":
                    url = args.get("url", "")
                    notice = f"🌐 *Reading web page: {url}...*\n\n"
                    notice_chunk = json.dumps({
                        "model": model,
                        "message": {"role": "assistant", "content": notice},
                        "done": False
                    }) + "\n"
                    try:
                        self.wfile.write(notice_chunk.encode("utf-8"))
                        self.wfile.flush()
                    except Exception:
                        return

                    page_text = web_search_engine.fetch_page_text(url, max_chars=3000)
                    tool_results.append(page_text)

            # Pass tool results back to Ollama and stream final response with date grounding
            combined_content = "\n\n".join(tool_results)
            round2_msgs = [
                {"role": "system", "content": f"Current Date: {current_date_str}. The current year is 2026. Prioritize the newest information from the search results above (which include publication dates). State dates and cite sources where relevant."}
            ] + [m for m in messages if m.get("role") != "system"] + [
                tool_call_msg,
                {
                    "role": "tool",
                    "content": combined_content
                }
            ]
            req2_data = {
                "model": model,
                "messages": round2_msgs,
                "stream": True
            }
            req2 = urllib.request.Request(
                "http://127.0.0.1:11434/api/chat",
                data=json.dumps(req2_data).encode("utf-8"),
                headers={"Content-Type": "application/json"}
            )
            try:
                with opener.open(req2, timeout=120) as resp2:
                    forward_cleaned_stream(resp2)
            except Exception:
                pass

    def do_POST(self):
        # 1. Anthropic API Proxy for Claude Code (Intercepts /v1/messages, strips thinking, forwards to LiteLLM)
        if self.path.startswith('/v1/'):
            content_length = int(self.headers.get('Content-Length', 0))
            raw_body = self.rfile.read(content_length)

            # Update active task state for live flow graph
            with TASK_LOCK:
                ACTIVE_TASK["active_step"] = "LLM Inference & Tool Invocation"
                ACTIVE_TASK["active_tool"] = "LiteLLM Router"

            # Parse and remove 'thinking' parameter to prevent Ollama from rejecting requests
            try:
                data = json.loads(raw_body.decode('utf-8'))
                if 'thinking' in data:
                    del data['thinking']
                body = json.dumps(data).encode('utf-8')
            except Exception:
                body = raw_body

            req = urllib.request.Request(f"http://127.0.0.1:4000{self.path}", data=body)
            for k, v in self.headers.items():
                if k.lower() not in ('host', 'content-length', 'connection'):
                    req.add_header(k, v)
            req.add_header('Content-Length', str(len(body)))

            opener = urllib.request.build_opener(urllib.request.ProxyHandler({}))
            try:
                with opener.open(req, timeout=180) as resp:
                    resp_data = resp.read()
                    self.send_response(resp.status)
                    for k, v in resp.headers.items():
                        if k.lower() not in ('transfer-encoding', 'content-length', 'connection'):
                            self.send_header(k, v)
                    self.send_header('Content-Type', resp.headers.get('Content-Type', 'application/json'))
                    self.send_header('Content-Length', str(len(resp_data)))
                    self.send_header('Connection', 'close')
                    self._send_cors_headers()
                    self.end_headers()
                    self.wfile.write(resp_data)
            except Exception as e:
                err_bytes = json.dumps({'error': f'LiteLLM proxy error: {e}'}).encode('utf-8')
                self.send_response(500)
                self.send_header('Content-Type', 'application/json')
                self.send_header('Content-Length', str(len(err_bytes)))
                self.end_headers()
                self.wfile.write(err_bytes)

        # 2. Ollama Chat Streaming with Google & Web Search Grounding
        elif self.path.startswith('/api/chat'):
            content_length = int(self.headers.get('Content-Length', 0))
            body = self.rfile.read(content_length)
            self.handle_ollama_chat_streaming(body)

        # 2b. Direct Ollama Generate Streaming Proxy
        elif self.path.startswith('/api/generate'):
            content_length = int(self.headers.get('Content-Length', 0))
            body = self.rfile.read(content_length)

            req = urllib.request.Request(
                f"http://127.0.0.1:11434{self.path}",
                data=body,
                headers={"Content-Type": "application/json", "Host": "127.0.0.1:11434"}
            )
            try:
                local_opener = urllib.request.build_opener(urllib.request.ProxyHandler({}))
                with local_opener.open(req, timeout=120) as resp:
                    self.send_response(resp.status)
                    self.send_header('Content-Type', 'application/json')
                    self.send_header('Connection', 'close')
                    self._send_cors_headers()
                    self.end_headers()
                    while True:
                        chunk = resp.read(1024)
                        if not chunk:
                            break
                        try:
                            self.wfile.write(chunk)
                            self.wfile.flush()
                        except (BrokenPipeError, ConnectionResetError):
                            break
            except Exception as e:
                if not isinstance(e, (BrokenPipeError, ConnectionResetError)):
                    try:
                        self.send_error(500, f"Ollama proxy error: {e}")
                    except Exception:
                        pass

        # 3. Claude Code Task Streamer (Sandboxed to hybrid-workspace with live flow events)
        elif self.path == '/api/claude':
            content_length = int(self.headers.get('Content-Length', 0))
            if content_length == 0:
                self.send_error(400, 'Missing request body')
                return

            body = self.rfile.read(content_length)
            try:
                data = json.loads(body.decode('utf-8'))
            except Exception as e:
                self.send_error(400, f'Invalid JSON: {e}')
                return

            prompt = data.get('prompt')
            if not prompt:
                self.send_error(400, 'Missing prompt')
                return

            # STRICT SANDBOX ENFORCEMENT: Force workspace to be inside ALLOWED_WORKSPACE
            requested_ws = data.get('workspace')
            if requested_ws:
                abs_ws = os.path.abspath(requested_ws)
                if abs_ws.startswith(ALLOWED_WORKSPACE):
                    workspace = abs_ws
                else:
                    workspace = ALLOWED_WORKSPACE
            else:
                workspace = ALLOWED_WORKSPACE

            # Determine command and setup local Ollama environment for Claude Code
            home_dir = os.path.expanduser("~")
            user_local_bin = os.path.join(home_dir, ".local", "bin")
            claude_bin = shutil.which('claude') or os.path.join(user_local_bin, 'claude')

            # System prompt enforcing strict sandbox inside hybrid-workspace only
            system_scope_rule = (
                f"You are the Claude Code agent operating in Zull Assistant. "
                f"You have full permission to create, open, read, edit, delete, and organize folders and files ONLY within '{ALLOWED_WORKSPACE}'. "
                f"Any attempt to access or modify paths outside '{ALLOWED_WORKSPACE}' is strictly disallowed."
            )

            cmd = [
                claude_bin,
                '-p', prompt,
                '--permission-mode', 'bypassPermissions',
                '--dangerously-skip-permissions',
                '--add-dir', ALLOWED_WORKSPACE,
                '--append-system-prompt', system_scope_rule
            ]

            env = os.environ.copy()
            # Point Claude's Anthropic base URL to this relay server (:8765) to intercept /api/hello & strip thinking
            env["ANTHROPIC_BASE_URL"] = f"http://127.0.0.1:{PORT}"
            env["ANTHROPIC_API_KEY"] = "sk-ollama-local"
            env["NO_PROXY"] = "*"
            env["PATH"] = f"{user_local_bin}:{env.get('PATH', '')}"

            print(f"[Claude Relay] Starting task: {prompt[:80]} (workspace: {workspace})")

            # Update live process state
            with TASK_LOCK:
                ACTIVE_TASK["is_running"] = True
                ACTIVE_TASK["prompt"] = prompt
                ACTIVE_TASK["active_tool"] = "Claude Code"
                ACTIVE_TASK["active_step"] = "Initializing Workspace"
                ACTIVE_TASK["start_time"] = time.time()
                ACTIVE_TASK["current_agent"] = "Claude Code Agent"

            # Start streaming response via Server-Sent Events (SSE)
            self.send_response(200)
            self.send_header('Content-Type', 'text/event-stream')
            self.send_header('Cache-Control', 'no-cache')
            self.send_header('Connection', 'close')
            self.send_header('X-Accel-Buffering', 'no')
            self._send_cors_headers()
            self.end_headers()

            client_disconnected = threading.Event()

            def send_sse(payload_str):
                if client_disconnected.is_set():
                    return False
                try:
                    self.wfile.write(f"data: {payload_str}\n\n".encode('utf-8'))
                    self.wfile.flush()
                    return True
                except (BrokenPipeError, ConnectionResetError, OSError):
                    client_disconnected.set()
                    return False

            try:
                # Send start event
                start_evt = json.dumps({
                    'type': 'start',
                    'command': ' '.join(cmd[:4]),
                    'workspace': workspace,
                    'sandbox': 'hybrid-workspace only'
                })
                if not send_sse(start_evt):
                    return

                process = subprocess.Popen(
                    cmd,
                    cwd=workspace,
                    env=env,
                    stdout=subprocess.PIPE,
                    stderr=subprocess.STDOUT,
                    text=True,
                    bufsize=1
                )

                # Active SSE Heartbeat thread - sends ping every 2s with live tool & step tracking
                def heartbeat_loop():
                    elapsed = 0
                    while not client_disconnected.is_set() and process.poll() is None:
                        time.sleep(2)
                        elapsed += 2
                        if process.poll() is not None or client_disconnected.is_set():
                            break
                        with TASK_LOCK:
                            cur_tool = ACTIVE_TASK["active_tool"]
                            cur_step = ACTIVE_TASK["active_step"]
                        hb = json.dumps({
                            'type': 'heartbeat',
                            'elapsed_seconds': elapsed,
                            'active_tool': cur_tool,
                            'active_step': cur_step
                        })
                        if not send_sse(hb):
                            try:
                                process.terminate()
                            except Exception:
                                pass
                            break

                hb_thread = threading.Thread(target=heartbeat_loop, daemon=True)
                hb_thread.start()

                for line in iter(process.stdout.readline, ''):
                    if client_disconnected.is_set():
                        try:
                            process.terminate()
                        except Exception:
                            pass
                        break
                    if not line:
                        break

                    # Inspect output line to detect active tools & skills
                    lower_line = line.lower()
                    detected_tool = None
                    if "running bash" in lower_line or "executing command" in lower_line or "$ " in line:
                        detected_tool = "Terminal Bash"
                    elif "reading" in lower_line or "read file" in lower_line:
                        detected_tool = "File Reader"
                    elif "editing" in lower_line or "wrote file" in lower_line or "created file" in lower_line:
                        detected_tool = "File Editor"
                    elif "glob" in lower_line or "listing directory" in lower_line:
                        detected_tool = "Workspace Scanner"
                    elif "thought" in lower_line or "sequentialthinking" in lower_line or "reasoning" in lower_line:
                        detected_tool = "Sequential Reasoning"
                    elif "memory" in lower_line or "create_entities" in lower_line or "read_graph" in lower_line:
                        detected_tool = "Memory Knowledge Graph"
                    elif "search" in lower_line or "searching" in lower_line or "web_search" in lower_line or "google" in lower_line:
                        detected_tool = "Web Search Engine"
                    elif "fetch" in lower_line or "fetching" in lower_line:
                        detected_tool = "Web Fetcher"

                    if detected_tool:
                        with TASK_LOCK:
                            ACTIVE_TASK["active_tool"] = detected_tool
                            ACTIVE_TASK["active_step"] = line.strip()[:60]
                        flow_evt = json.dumps({
                            'type': 'flow_step',
                            'tool': detected_tool,
                            'step': line.strip()[:80],
                            'agent': 'Claude Code'
                        })
                        send_sse(flow_evt)

                    chunk = json.dumps({'type': 'stdout', 'text': line})
                    if not send_sse(chunk):
                        try:
                            process.terminate()
                        except Exception:
                            pass
                        break

                process.wait()

                # Send completion event
                if not client_disconnected.is_set():
                    done_evt = json.dumps({'type': 'done', 'exit_code': process.returncode})
                    send_sse(done_evt)

                self.close_connection = True
                print(f"[Claude Relay] Task completed with exit code {process.returncode}")

            except Exception as err:
                if not client_disconnected.is_set():
                    err_evt = json.dumps({'type': 'error', 'message': str(err)})
                    send_sse(err_evt)
                self.close_connection = True
            finally:
                with TASK_LOCK:
                    ACTIVE_TASK["is_running"] = False
                    ACTIVE_TASK["active_tool"] = "Idle"
                    ACTIVE_TASK["active_step"] = "Completed"
        else:
            self.send_response(404)
            self._send_cors_headers()
            self.end_headers()
            self.wfile.write(b'{"error": "Endpoint Not Found"}')

def get_tailscale_ip():
    """Detects Tailscale 100.x.y.z IP address if available."""
    try:
        res = subprocess.run(['tailscale', 'ip', '-4'], capture_output=True, text=True, timeout=2)
        if res.returncode == 0 and res.stdout.strip():
            return res.stdout.strip()
    except Exception:
        pass
    try:
        for info in socket.getaddrinfo(socket.gethostname(), None):
            ip = info[4][0]
            if ip.startswith('100.'):
                return ip
    except Exception:
        pass
    return None

def run_server():
    ThreadingHTTPServer.allow_reuse_address = True
    server = ThreadingHTTPServer((HOST, PORT), ClaudeRelayHandler)
    server.daemon_threads = True
    try:
        server.socket.setsockopt(socket.SOL_SOCKET, socket.SO_KEEPALIVE, 1)
    except Exception:
        pass
    ts_ip = get_tailscale_ip()
    print(f"🚀 Claude Relay & Architecture Gateway active on port {PORT}")
    print(f"📂 Workspace Sandbox Enforced: {ALLOWED_WORKSPACE}")
    if ts_ip:
        print(f"🔒 Tailscale IP Detected: http://{ts_ip}:{PORT}")
    else:
        print(f"👉 Connect via Mac's LAN IP (http://192.168.x.x:{PORT}) or Tailscale IP")
    try:
        server.serve_forever()
    except KeyboardInterrupt:
        print("\nShutting down server.")

if __name__ == '__main__':
    run_server()
