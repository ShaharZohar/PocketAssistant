#!/usr/bin/env python3
"""
claude_relay_server.py - Mobile-to-Claude Relay Daemon
Enables Android mobile assistant to execute Claude Code commands on the Mac host
and stream real-time terminal stdout back to the mobile device.
"""

import os
import sys
import json
import shutil
import subprocess
import socketserver
import http.server

PORT = 8765
HOST = '0.0.0.0'  # Bind to all interfaces for LAN access from Android device

class ClaudeRelayHandler(http.server.BaseHTTPRequestHandler):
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
            self.send_response(200)
            self.send_header('Content-Type', 'application/json')
            self._send_cors_headers()
            self.end_headers()
            
            # Check Claude & Ollama status
            claude_installed = shutil.which('claude') is not None
            response = {
                'status': 'online',
                'claude_available': claude_installed,
                'default_workspace': os.getcwd()
            }
            self.wfile.write(json.dumps(response).encode('utf-8'))
        elif self.path.startswith('/api/tags') or self.path.startswith('/api/version'):
            # Proxy GET to local Ollama daemon
            import urllib.request
            req = urllib.request.Request(
                f"http://localhost:11434{self.path}",
                headers={"Host": "localhost:11434"}
            )
            try:
                with urllib.request.urlopen(req, timeout=10) as resp:
                    self.send_response(resp.status)
                    self.send_header('Content-Type', 'application/json')
                    self._send_cors_headers()
                    self.end_headers()
                    self.wfile.write(resp.read())
            except Exception as e:
                self.send_error(500, f"Ollama proxy error: {e}")
        else:
            self.send_response(404)
            self._send_cors_headers()
            self.end_headers()
            self.wfile.write(b'{"error": "Not Found"}')

    def do_POST(self):
        if self.path.startswith('/api/chat') or self.path.startswith('/api/generate'):
            # Stream proxy directly to local Ollama daemon
            content_length = int(self.headers.get('Content-Length', 0))
            body = self.rfile.read(content_length)
            
            import urllib.request
            req = urllib.request.Request(
                f"http://localhost:11434{self.path}",
                data=body,
                headers={"Content-Type": "application/json", "Host": "localhost:11434"}
            )
            try:
                with urllib.request.urlopen(req, timeout=120) as resp:
                    self.send_response(resp.status)
                    self.send_header('Content-Type', 'application/json')
                    self._send_cors_headers()
                    self.end_headers()
                    while True:
                        chunk = resp.read(1024)
                        if not chunk:
                            break
                        self.wfile.write(chunk)
                        self.wfile.flush()
            except Exception as e:
                self.send_error(500, f"Ollama proxy error: {e}")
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
            claude_bin = shutil.which('claude') or '/Users/shahar/.local/bin/claude'
            cmd = [claude_bin, '-p', prompt, '--dangerously-skip-permissions']

            env = os.environ.copy()
            env["ANTHROPIC_BASE_URL"] = "http://127.0.0.1:4000"
            env["ANTHROPIC_API_KEY"] = "sk-ollama-local"
            env["PATH"] = f"/Users/shahar/.local/bin:{env.get('PATH', '')}"

            # Start streaming response via Server-Sent Events (SSE)
            self.send_response(200)
            self.send_header('Content-Type', 'text/event-stream')
            self.send_header('Cache-Control', 'no-cache')
            self.send_header('Connection', 'keep-alive')
            self._send_cors_headers()
            self.end_headers()

            try:
                # Send start event
                start_evt = json.dumps({'type': 'start', 'command': ' '.join(cmd), 'workspace': workspace})
                self.wfile.write(f"data: {start_evt}\n\n".encode('utf-8'))
                self.wfile.flush()

                process = subprocess.Popen(
                    cmd,
                    cwd=workspace,
                    env=env,
                    stdout=subprocess.PIPE,
                    stderr=subprocess.STDOUT,
                    text=True,
                    bufsize=1
                )

                for line in iter(process.stdout.readline, ''):
                    if not line:
                        break
                    chunk = json.dumps({'type': 'stdout', 'text': line})
                    self.wfile.write(f"data: {chunk}\n\n".encode('utf-8'))
                    self.wfile.flush()

                process.wait()

                # Send completion event
                done_evt = json.dumps({'type': 'done', 'exit_code': process.returncode})
                self.wfile.write(f"data: {done_evt}\n\n".encode('utf-8'))
                self.wfile.flush()

            except Exception as err:
                err_evt = json.dumps({'type': 'error', 'message': str(err)})
                self.wfile.write(f"data: {err_evt}\n\n".encode('utf-8'))
                self.wfile.flush()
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
    socketserver.TCPServer.allow_reuse_address = True
    with socketserver.TCPServer((HOST, PORT), ClaudeRelayHandler) as httpd:
        ts_ip = get_tailscale_ip()
        print(f"🚀 Claude Relay Server active on port {PORT}")
        if ts_ip:
            print(f"🔒 Tailscale IP Detected: http://{ts_ip}:{PORT} (Enter this in your Android App!)")
        else:
            print(f"👉 Connect via Mac's LAN IP (e.g. http://192.168.x.x:{PORT}) or Tailscale IP")
        try:
            httpd.serve_forever()
        except KeyboardInterrupt:
            print("\nShutting down server.")

if __name__ == '__main__':
    run_server()

