#!/usr/bin/env python3
"""
claude_relay_server.py - Mobile-to-Claude Relay Daemon
Enables Android mobile assistant to execute Claude Code commands on the Mac host
and stream real-time terminal stdout back to the mobile device.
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

import json
import time
import shutil
import socket
import threading
import subprocess
import http.server
from http.server import ThreadingHTTPServer

PORT = 8765
HOST = '0.0.0.0'  # Bind to all interfaces for LAN access from Android device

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
        self.send_header('Access-Control-Allow-Methods', 'GET, POST, OPTIONS')
        self.send_header('Access-Control-Allow-Headers', 'Content-Type, Authorization')

    def do_OPTIONS(self):
        self.send_response(204)
        self._send_cors_headers()
        self.end_headers()

    def do_GET(self):
        if self.path == '/health':
            claude_installed = shutil.which('claude') is not None
            response = {
                'status': 'online',
                'claude_available': claude_installed,
                'default_workspace': os.getcwd()
            }
            body = json.dumps(response).encode('utf-8')
            self.send_response(200)
            self.send_header('Content-Type', 'application/json')
            self.send_header('Content-Length', str(len(body)))
            self._send_cors_headers()
            self.end_headers()
            self.wfile.write(body)
        elif self.path in ('/apk', '/download', '/zull', '/ZullAssistant.apk', '/PocketAssistant.apk'):
            base_dir = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
            apk_path = os.path.join(base_dir, 'ZullAssistant.apk')
            if not os.path.exists(apk_path):
                apk_path = os.path.join(base_dir, 'PocketAssistant.apk')
            if not os.path.exists(apk_path):
                apk_path = os.path.join(base_dir, 'pocket-assistant', 'app', 'build', 'outputs', 'apk', 'debug', 'app-debug.apk')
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
            import urllib.request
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

    def do_POST(self):
        if self.path.startswith('/api/chat') or self.path.startswith('/api/generate'):
            # Stream proxy directly to local Ollama daemon
            content_length = int(self.headers.get('Content-Length', 0))
            body = self.rfile.read(content_length)
            
            import urllib.request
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
            workspace = data.get('workspace') or os.getcwd()

            if not prompt:
                self.send_error(400, 'Missing prompt')
                return

            # Determine command and setup 100% local Ollama environment for Claude Code
            home_dir = os.path.expanduser("~")
            user_local_bin = os.path.join(home_dir, ".local", "bin")
            claude_bin = shutil.which('claude') or os.path.join(user_local_bin, 'claude')
            cmd = [claude_bin, '-p', prompt, '--dangerously-skip-permissions']

            env = os.environ.copy()
            env["ANTHROPIC_BASE_URL"] = "http://127.0.0.1:4000"
            env["ANTHROPIC_API_KEY"] = "sk-ollama-local"
            env["PATH"] = f"{user_local_bin}:{env.get('PATH', '')}"

            print(f"[Claude Relay] Starting task: {prompt[:80]}")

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
                start_evt = json.dumps({'type': 'start', 'command': ' '.join(cmd), 'workspace': workspace})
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

                # Active SSE Heartbeat thread - sends ping every 2 seconds to prevent mobile/Tailscale NAT timeout
                def heartbeat_loop():
                    elapsed = 0
                    while not client_disconnected.is_set() and process.poll() is None:
                        time.sleep(2)
                        elapsed += 2
                        if process.poll() is not None or client_disconnected.is_set():
                            break
                        hb = json.dumps({'type': 'heartbeat', 'elapsed_seconds': elapsed})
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
    # Fallback to scanning network interfaces for 100.x.x.x
    try:
        import socket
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
    print(f"🚀 Claude Relay Server (Multi-threaded & SSE Heartbeat) active on port {PORT}")
    if ts_ip:
        print(f"🔒 Tailscale IP Detected: http://{ts_ip}:{PORT} (Enter this in your Android App!)")
    else:
        print(f"👉 Connect via Mac's LAN IP (e.g. http://192.168.x.x:{PORT}) or Tailscale IP")
    try:
        server.serve_forever()
    except KeyboardInterrupt:
        print("\nShutting down server.")

if __name__ == '__main__':
    run_server()

