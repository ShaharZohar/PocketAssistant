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
import hmac
import json
import time
import uuid
import shutil
import socket
import secrets
import argparse
import threading
import subprocess
import urllib.request
import urllib.parse
import http.server
from http.server import ThreadingHTTPServer

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import web_search_engine
import tts_service

PORT = int(os.environ.get('RELAY_PORT', 8765))
HOST = os.environ.get('RELAY_HOST', '0.0.0.0')  # Bind to all interfaces by default for LAN / Tailscale access
RELAY_AUTH_TOKEN = os.environ.get('RELAY_AUTH_TOKEN', '').strip()
TAILSCALE_ONLY = os.environ.get('RELAY_TAILSCALE_ONLY', '').strip().lower() in ('1', 'true', 'yes')
CORS_ORIGIN = os.environ.get('RELAY_CORS_ORIGIN', '*')


def extract_bearer_token(auth_header: str | None) -> str | None:
    """Extracts a Bearer token from an Authorization header, matching the scheme case-insensitively."""
    if not auth_header:
        return None
    parts = auth_header.strip().split(None, 1)
    if len(parts) < 2 or parts[0].lower() != 'bearer':
        return None
    token = parts[1].strip()
    return token if token else None


def is_authorized(auth_header: str | None, expected_token: str | None) -> bool:
    """Validates the Authorization Bearer token using constant-time comparison."""
    if not expected_token:
        return True
    provided = extract_bearer_token(auth_header)
    if not provided:
        return False
    return hmac.compare_digest(provided, expected_token)


def resolve_bind_hosts(tailscale_only: bool, ts_ip: str | None, default_host: str = '0.0.0.0') -> list[str]:
    """Resolves bind addresses: Tailscale IP + 127.0.0.1 when tailscale_only is enabled, else default_host."""
    if tailscale_only:
        if ts_ip and ts_ip != '127.0.0.1':
            return ['127.0.0.1', ts_ip]
        return ['127.0.0.1']
    return [default_host]

# Strict Workspace Sandbox: Claude Code is strictly confined to hybrid-workspace
# Strict Workspace Sandbox: Claude Code is strictly confined to hybrid-workspace
ALLOWED_WORKSPACE = os.path.abspath(os.path.join(os.path.dirname(__file__), '..'))
SESSIONS_SCRATCH_DIR = os.path.join(ALLOWED_WORKSPACE, 'scratch', 'sessions')
os.makedirs(SESSIONS_SCRATCH_DIR, exist_ok=True)
MASTER_PLAN_FILE = None
TASKS_FILE = None
PLAN_LOCK = threading.Lock()

def get_session_dir(session_id: str = "default", create: bool = True) -> str:
    """Returns the dedicated scratch folder for the given session ID."""
    clean_id = re.sub(r'[^a-zA-Z0-9_\-]', '_', str(session_id or 'default'))
    path = os.path.join(SESSIONS_SCRATCH_DIR, clean_id)
    if create:
        os.makedirs(path, exist_ok=True)
    return path

def get_session_plan_file(session_id: str = "default") -> str:
    if MASTER_PLAN_FILE:
        return MASTER_PLAN_FILE
    return os.path.join(get_session_dir(session_id), 'MASTER_PLAN.md')

def get_session_tasks_file(session_id: str = "default") -> str:
    if TASKS_FILE:
        return TASKS_FILE
    return os.path.join(get_session_dir(session_id), 'TASKS.md')

def get_session_log_file(session_id: str = "default") -> str:
    return os.path.join(get_session_dir(session_id), 'session.log')

def get_session_claude_md(session_id: str = "default") -> str:
    return os.path.join(get_session_dir(session_id), 'CLAUDE.md')

def init_master_plan(prompt, workspace, session_id="default"):
    """Initializes MASTER_PLAN.md and logs the start of a task into TASKS.md inside session scratch directory."""
    timestamp = time.strftime("%Y-%m-%d %H:%M:%S")
    plan_file = get_session_plan_file(session_id)
    tasks_file = get_session_tasks_file(session_id)
    clean_id = re.sub(r'[^a-zA-Z0-9_\-]', '_', str(session_id or 'default'))
    with PLAN_LOCK:
        try:
            with open(plan_file, 'w', encoding='utf-8') as f:
                f.write(f"# Master Execution Plan & Task Synchronization\n\n")
                f.write(f"**Session ID:** `{clean_id}`  \n")
                f.write(f"**Last Synchronized:** `{timestamp}`  \n")
                f.write(f"**Status:** `IN_PROGRESS` ⚡  \n")
                f.write(f"**Workspace:** `{workspace}`  \n")
                f.write(f"**Active Agent:** Claude Code CLI (Clean Session)  \n\n")
                f.write(f"## 1. Primary Objective\n")
                f.write(f"> {prompt}\n\n")
                f.write(f"## 2. Dynamic Execution Roadmap & Milestones\n")
                f.write(f"- [x] Initialized workspace and session sandbox (`{timestamp}`)\n")
                f.write(f"- [/] Executing tasks and tool actions from scratch...\n\n")
                f.write(f"## 3. Real-Time Tool & Step Ledger\n")
                f.write(f"| Timestamp | Tool / Agent | Step / Action | Status |\n")
                f.write(f"|---|---|---|---|\n")
                f.write(f"| `{timestamp}` | Claude Code | Initializing session | Running |\n\n")
                f.write(f"## 4. Final Response / Outcome\n")
                f.write(f"*Task in progress...*\n")
        except Exception as e:
            print(f"[MasterPlan] Error initializing master plan: {e}")

        try:
            with open(tasks_file, 'a', encoding='utf-8') as f:
                f.write(f"\n### Task Started: `{timestamp}` (Session: {clean_id})\n")
                f.write(f"- **Prompt:** {prompt}\n")
                f.write(f"- **Status:** `IN_PROGRESS`\n")
                f.write(f"- **Execution Trace:**\n")
        except Exception as e:
            print(f"[MasterPlan] Error updating tasks file: {e}")

        try:
            session_claude_file = get_session_claude_md(session_id)
            with open(session_claude_file, 'w', encoding='utf-8') as f:
                f.write(f"# Session Claude Instructions (Session: {clean_id})\n\n")
                f.write("You are Claude Code, an expert autonomous CLI software engineering tool.\n")
                f.write("When given a request, investigate, plan, and implement the solution directly from scratch.\n")
                f.write("Do NOT review git status, diffs, git history, or the PocketAssistant project unless specifically instructed.\n")
        except Exception as e:
            print(f"[MasterPlan] Error writing session CLAUDE.md: {e}")

def record_plan_step(tool, step, detail="", session_id="default"):
    """Appends an active step to MASTER_PLAN.md ledger and TASKS.md inside session scratch directory."""
    timestamp = time.strftime("%H:%M:%S")
    plan_file = get_session_plan_file(session_id)
    tasks_file = get_session_tasks_file(session_id)
    with PLAN_LOCK:
        if os.path.exists(plan_file):
            try:
                with open(plan_file, 'r', encoding='utf-8') as f:
                    content = f.read()

                clean_step = step.replace('|', '/').replace('\n', ' ')[:100]
                clean_detail = detail.replace('|', '/').replace('\n', ' ')[:100] if detail else clean_step
                new_row = f"| `{timestamp}` | {tool} | {clean_detail} | Done |\n"

                if "## 4. Final Response" in content:
                    parts = content.split("## 4. Final Response")
                    updated = parts[0] + new_row + "\n## 4. Final Response" + parts[1]
                else:
                    updated = content + new_row

                with open(plan_file, 'w', encoding='utf-8') as f:
                    f.write(updated)
            except Exception as e:
                print(f"[MasterPlan] Error recording step: {e}")

        try:
            with open(tasks_file, 'a', encoding='utf-8') as f:
                f.write(f"  - [{timestamp}] {tool}: {step}\n")
        except Exception:
            pass

def finalize_master_plan(status, exit_code, summary="", session_id="default"):
    """Finalizes MASTER_PLAN.md and TASKS.md with terminal status and summary inside session scratch directory."""
    timestamp = time.strftime("%Y-%m-%d %H:%M:%S")
    plan_file = get_session_plan_file(session_id)
    tasks_file = get_session_tasks_file(session_id)
    with PLAN_LOCK:
        if os.path.exists(plan_file):
            try:
                with open(plan_file, 'r', encoding='utf-8') as f:
                    content = f.read()

                badge = "COMPLETED" if status == "COMPLETED" else "FAILED"
                content = content.replace("`IN_PROGRESS` ⚡", f"`{badge}` (Code: {exit_code})")
                content = content.replace("- [/] Executing tasks and tool actions from scratch...\n", f"- [x] Execution finished with exit code {exit_code} (`{timestamp}`)\n")
                content = content.replace("- [/] Executing tasks and tool actions...\n", f"- [x] Execution finished with exit code {exit_code} (`{timestamp}`)\n")

                clean_summary = summary.strip() or "Execution finished."
                summary_section = (
                    f"## 4. Final Response / Outcome\n"
                    f"**Completed At:** `{timestamp}`  \n"
                    f"**Exit Code:** `{exit_code}`  \n"
                    f"**Status:** `{badge}`  \n\n"
                    f"```text\n{clean_summary}\n```\n"
                )
                if "## 4. Final Response" in content:
                    parts = content.split("## 4. Final Response")
                    content = parts[0] + summary_section
                else:
                    content += "\n" + summary_section

                with open(plan_file, 'w', encoding='utf-8') as f:
                    f.write(content)
            except Exception as e:
                print(f"[MasterPlan] Error finalizing plan: {e}")

        try:
            with open(tasks_file, 'a', encoding='utf-8') as f:
                f.write(f"- **Outcome:** `{status}` (exit code {exit_code}) at `{timestamp}`\n")
        except Exception:
            pass

ACTIVE_TERMINAL_SESSIONS = set()
TERMINAL_LOCK = threading.Lock()

def is_terminal_viewer_running(session_id: str) -> bool:
    """Checks if a terminal viewer process or window for this session is already running."""
    if sys.platform != 'darwin':
        return False
    clean_id = re.sub(r'[^a-zA-Z0-9_\-]', '_', str(session_id or 'default'))
    with TERMINAL_LOCK:
        in_memory = clean_id in ACTIVE_TERMINAL_SESSIONS

    # 1. Check if tail or viewer process for this session is actively running
    try:
        res = subprocess.run(
            f"pgrep -f 'scratch/sessions/{clean_id}'",
            shell=True,
            capture_output=True,
            text=True,
            timeout=2
        )
        if res.returncode == 0 and res.stdout.strip():
            with TERMINAL_LOCK:
                ACTIVE_TERMINAL_SESSIONS.add(clean_id)
            return True
        elif res.returncode == 1:
            # Process definitely not running
            with TERMINAL_LOCK:
                ACTIVE_TERMINAL_SESSIONS.discard(clean_id)
            return False
    except Exception:
        pass

    # 2. Check if Terminal window exists via AppleScript if in memory
    if in_memory:
        try:
            osa = f'''tell application "Terminal"
    if not (exists (windows)) then return "0"
    repeat with w in windows
        try
            set wTitle to name of w
            set tabTitles to ""
            try
                set tabTitles to custom title of tabs of w as string
            end try
            if (wTitle contains "ClaudeCode_Session_{clean_id}") or (tabTitles contains "ClaudeCode_Session_{clean_id}") then
                return "1"
            end if
        end try
    end repeat
    return "0"
end tell'''
            res = subprocess.run(['osascript', '-e', osa], capture_output=True, text=True, timeout=2)
            if res.returncode == 0:
                out = res.stdout.strip()
                if out == "1":
                    return True
                elif out == "0":
                    with TERMINAL_LOCK:
                        ACTIVE_TERMINAL_SESSIONS.discard(clean_id)
                    return False
        except Exception:
            pass

    return in_memory

def open_laptop_terminal(session_id: str, prompt: str, workspace: str):
    """Opens a clean macOS Terminal window displaying live output for the session via LaunchServices and AppleScript.
    Reuses existing window if already open for this session."""
    if sys.platform != 'darwin':
        return
    try:
        clean_id = re.sub(r'[^a-zA-Z0-9_\-]', '_', str(session_id or 'default'))
        session_dir = get_session_dir(clean_id)
        log_file = get_session_log_file(clean_id)
        timestamp = time.strftime('%Y-%m-%d %H:%M:%S')

        # If terminal viewer is already running for this session, reuse it!
        if is_terminal_viewer_running(clean_id):
            print(f"[Claude Relay] Terminal viewer already running for session '{clean_id}'. Reusing existing window.")
            with open(log_file, 'a', encoding='utf-8') as f:
                f.write(f"\n\n{'='*64}\n")
                f.write(f"⚡ [New Message]: {prompt}\n")
                f.write(f"   Session:   {clean_id}\n")
                f.write(f"   Timestamp: {timestamp}\n")
                f.write(f"{'='*64}\n\n")
            return

        # Ensure session log exists
        if not os.path.exists(log_file):
            with open(log_file, 'w', encoding='utf-8') as f:
                f.write(f"=== Claude Code Session {clean_id} ===\nWorkspace: {workspace}\nPrompt: {prompt}\nStarted: {timestamp}\n==================================================\n\n")
        else:
            with open(log_file, 'a', encoding='utf-8') as f:
                f.write(f"\n\n{'='*64}\n")
                f.write(f"⚡ [Session Re-opened]: {clean_id}\n")
                f.write(f"   Prompt:    {prompt}\n")
                f.write(f"   Timestamp: {timestamp}\n")
                f.write(f"{'='*64}\n\n")

        # Native macOS .command executable file
        viewer_script = os.path.join(session_dir, 'viewer.command')
        with open(viewer_script, 'w', encoding='utf-8') as f:
            f.write("#!/usr/bin/env bash\n")
            f.write(f'printf "\\033]0;ClaudeCode_Session_{clean_id}\\007"\n')
            f.write("clear\n")
            f.write('echo "================================================================"\n')
            f.write(f'echo "  ⚡ Claude Code Controller - Live Laptop Terminal"\n')
            f.write(f'echo "  Session: {clean_id}"\n')
            f.write(f'echo "  Workspace: {workspace}"\n')
            f.write('echo "================================================================"\n')
            f.write("echo \"\"\n")
            f.write(f'tail -n +1 -f "{log_file}"\n')
        os.chmod(viewer_script, 0o755)

        # 1. First attempt: Launch via native macOS open command (bypasses AppleEvent restrictions)
        res = subprocess.run(['open', '-a', 'Terminal', viewer_script], capture_output=True, timeout=5)
        if res.returncode != 0:
            # 2. Fallback to AppleScript activation if open returned non-zero
            osa = f'''tell application "Terminal"
    activate
    do script "bash '{viewer_script}'"
end tell'''
            subprocess.run(['osascript', '-e', osa], capture_output=True, timeout=5)

        with TERMINAL_LOCK:
            ACTIVE_TERMINAL_SESSIONS.add(clean_id)
        print(f"[Claude Relay] Opened live terminal window for session '{clean_id}'.")
    except Exception as e:
        print(f"[Claude Relay] Note: could not open laptop terminal: {e}")

def close_laptop_terminal(session_id: str):
    """Closes macOS Terminal windows matching the session ID without blocking confirmation dialogs."""
    if sys.platform != 'darwin':
        return
    try:
        clean_id = re.sub(r'[^a-zA-Z0-9_\-]', '_', str(session_id or 'default'))
        with TERMINAL_LOCK:
            ACTIVE_TERMINAL_SESSIONS.discard(clean_id)

        # 1. Kill any tail or viewer processes for this session first so Terminal has no running child process
        subprocess.run(f"pkill -9 -f 'scratch/sessions/{clean_id}' 2>/dev/null", shell=True, capture_output=True, timeout=3)
        # 2. Close matching Terminal window without prompt (saving no)
        osa = f'''tell application "Terminal"
    set winList to every window
    repeat with w in winList
        try
            set wTitle to name of w
            set tabTitles to ""
            try
                set tabTitles to custom title of tabs of w as string
            end try
            if (wTitle contains "ClaudeCode_Session_{clean_id}") or (wTitle contains "{clean_id}") or (tabTitles contains "ClaudeCode_Session_{clean_id}") or (tabTitles contains "{clean_id}") then
                close w saving no
            end if
        end try
    end repeat
end tell'''
        subprocess.run(['osascript', '-e', osa], capture_output=True, timeout=5)
        print(f"[Claude Relay] Closed terminal window for session '{clean_id}'.")
    except Exception as e:
        print(f"[Claude Relay] Note: could not close laptop terminal: {e}")

def cleanup_session(session_id: str):
    """Closes laptop terminal and removes the scratch folder for the session."""
    clean_id = re.sub(r'[^a-zA-Z0-9_\-]', '_', str(session_id or 'default'))
    clear_session_exit_code(session_id)
    clear_session_exit_code(clean_id)
    close_laptop_terminal(clean_id)
    session_dir = os.path.join(SESSIONS_SCRATCH_DIR, clean_id)
    if os.path.exists(session_dir):
        try:
            shutil.rmtree(session_dir)
            print(f"[Claude Relay] Session {clean_id} scratch files cleared.")
        except Exception as e:
            print(f"[Claude Relay] Note: could not delete {session_dir}: {e}")

def cleanup_all_sessions():
    """Closes all session terminal windows and wipes scratch sessions."""
    if os.path.exists(SESSIONS_SCRATCH_DIR):
        for item in os.listdir(SESSIONS_SCRATCH_DIR):
            item_path = os.path.join(SESSIONS_SCRATCH_DIR, item)
            if os.path.isdir(item_path):
                cleanup_session(item)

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

# Global Interactive Approval Store
PENDING_APPROVALS = {}
APPROVAL_LOCK = threading.Lock()


def create_approval_request(action, details="", session_id=""):
    """Creates and registers a new pending interactive approval request."""
    request_id = str(uuid.uuid4())[:8]
    entry = {
        "request_id": request_id,
        "action": str(action).strip(),
        "details": str(details or ""),
        "session_id": str(session_id or ""),
        "status": "pending",
        "created_at": time.time(),
        "resolved_at": None,
        "reason": ""
    }
    with APPROVAL_LOCK:
        PENDING_APPROVALS[request_id] = entry
    return dict(entry)


def get_pending_approvals():
    """Returns all currently pending approval requests ordered by creation time."""
    with APPROVAL_LOCK:
        pending = [
            dict(v) for v in PENDING_APPROVALS.values()
            if v.get("status") == "pending"
        ]
    pending.sort(key=lambda item: item.get("created_at", 0.0))
    return {"pending": pending}


def get_approval_status(request_id):
    """Returns the current state dict for a given approval request ID, or None."""
    with APPROVAL_LOCK:
        entry = PENDING_APPROVALS.get(request_id)
        return dict(entry) if entry is not None else None


def respond_to_approval(request_id, approved, reason=""):
    """Resolves a pending approval request as approved or declined."""
    new_status = "approved" if approved else "declined"
    with APPROVAL_LOCK:
        entry = PENDING_APPROVALS.get(request_id)
        if entry is None:
            return None
        entry["status"] = new_status
        entry["resolved_at"] = time.time()
        entry["reason"] = str(reason or "")
        return dict(entry)

# Cache the most recent web search result for follow-up source questions
LAST_SEARCH_CONTEXT = {
    "query": "",
    "search_md": "",
    "timestamp": 0.0
}

SOURCE_QUERY_PATTERNS = [
    # English
    r'where\s+did\s+(you|this)\s+(find|get|come)',
    r'where\s+is\s+(this|it)\s+from',
    r'which\s+(site|website|page|source)',
    r'what\s+(is\s+the\s+)?(source|website|site|url|link)',
    r'how\s+do\s+you\s+know',
    r'(show|give|send)\s+(me\s+)?(the\s+)?(link|source|url|site)',
    r'^(source|link|url)\??$',
    # Hebrew
    r'איפה\s+(מצאת|ראית)',
    r'מאיפה\s+(זה|המידע|הבאת|ידוע|הגעת)',
    r'מאיזה\s+(אתר|מקור)',
    r'איזה\s+(אתר|מקור)',
    r'מה\s+ה(מקור|אתר|קישור)',
    r'איך\s+אתה\s+יודע',
    r'(תן|שלח)\s+(לי\s+)?(את\s+)?(ה)?(קישור|מקור|אתר)',
    r'^(מקור|קישור)\??$'
]

def is_asking_for_source(text: str) -> bool:
    lower = text.strip().lower()
    for pattern in SOURCE_QUERY_PATTERNS:
        if re.search(pattern, lower):
            return True
    return False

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

SERVER_START_TIME = time.time()


def get_system_metrics(server_start_time: float = SERVER_START_TIME) -> dict:
    """Collects lightweight macOS CPU, RAM, Ollama VRAM, and relay uptime telemetry."""
    try:
        cpu_count = os.cpu_count() or 1
        cpu_usage = max(0.0, min((os.getloadavg()[0] / cpu_count) * 100.0, 100.0))
    except Exception:
        cpu_usage = 0.0

    ram_total_gb = 0.0
    try:
        res = subprocess.run(['sysctl', '-n', 'hw.memsize'], capture_output=True, text=True, timeout=1.5)
        if res.returncode == 0 and res.stdout.strip().isdigit():
            ram_total_gb = int(res.stdout.strip()) / (1024 ** 3)
    except Exception:
        pass

    ram_used_gb = 0.0
    try:
        res = subprocess.run(['vm_stat'], capture_output=True, text=True, timeout=1.5)
        if res.returncode == 0:
            out = res.stdout
            ps_match = re.search(r'page size of (\d+) bytes', out)
            page_size = int(ps_match.group(1)) if ps_match else 16384
            active = int(m.group(1)) if (m := re.search(r'Pages active:\s+(\d+)', out)) else 0
            wired = int(m.group(1)) if (m := re.search(r'Pages wired down:\s+(\d+)', out)) else 0
            compressed = int(m.group(1)) if (m := re.search(r'Pages occupied by compressor:\s+(\d+)', out)) else 0
            ram_used_gb = ((active + wired + compressed) * page_size) / (1024 ** 3)
    except Exception:
        pass

    ram_usage = max(0.0, min((ram_used_gb / ram_total_gb) * 100.0, 100.0)) if ram_total_gb > 0 else 0.0

    vram_total_gb = ram_total_gb * 0.75 if ram_total_gb > 0 else 0.0
    vram_used_gb = 0.0
    try:
        with urllib.request.urlopen('http://127.0.0.1:11434/api/ps', timeout=1.5) as resp:
            ps_data = json.loads(resp.read().decode('utf-8'))
            models = ps_data.get('models', []) if isinstance(ps_data, dict) else []
            vram_used_gb = sum(int(m.get('size_vram', 0) or 0) for m in models if isinstance(m, dict)) / (1024 ** 3)
    except Exception:
        pass

    vram_usage = max(0.0, min((vram_used_gb / vram_total_gb) * 100.0, 100.0)) if vram_total_gb > 0 else 0.0
    uptime_seconds = max(0, int(time.time() - server_start_time))

    return {
        "cpu_usage": round(cpu_usage, 2),
        "ram_usage": round(ram_usage, 2),
        "ram_total_gb": round(ram_total_gb, 2),
        "ram_used_gb": round(ram_used_gb, 2),
        "vram_usage": round(vram_usage, 2),
        "vram_total_gb": round(vram_total_gb, 2),
        "vram_used_gb": round(vram_used_gb, 2),
        "uptime_seconds": uptime_seconds,
    }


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
        "metrics": get_system_metrics(),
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
            {"id": "client", "label": "PocketAssistant Mobile App", "type": "client", "status": "connected"},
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


def get_claude_controller_options():
    """Returns available options for the Claude Code CLI remote controller."""
    return {
        "status": "ok",
        "models": [
            {"id": "claude-3-7-sonnet-20250219", "short_id": "claude-3-7-sonnet", "name": "Claude 3.7 Sonnet (Hybrid/Local)", "desc": "Flagship hybrid reasoning model"},
            {"id": "claude-3-5-sonnet-20241022", "short_id": "claude-3-5-sonnet", "name": "Claude 3.5 Sonnet", "desc": "High speed & coding precision"},
            {"id": "claude-3-5-haiku-20241022", "short_id": "claude-3-5-haiku", "name": "Claude 3.5 Haiku", "desc": "Ultra-fast lightweight execution"},
            {"id": "qwen2.5:7b", "short_id": "qwen2.5:7b", "name": "Local Qwen 2.5 7B", "desc": "Zero-cost 100% offline local model"},
            {"id": "gemma4:31b", "short_id": "gemma4:31b", "name": "Local Gemma 4 31B", "desc": "Heavy reasoning private local model"}
        ],
        "permission_modes": [
            {"id": "bypassPermissions", "name": "Full Autonomous", "desc": "Auto-approve all tool actions (Out-of-Office recommended)"},
            {"id": "acceptNonDestructive", "name": "Safe Read-Only", "desc": "Auto-approve safe queries; hold on file edits"},
            {"id": "planOnly", "name": "Plan Only", "desc": "Draft architecture plan without editing files"}
        ],
        "thinking_presets": [
            {"tokens": 0, "label": "Off (Fastest)"},
            {"tokens": 2048, "label": "Standard (2K)"},
            {"tokens": 8000, "label": "Deep Reasoning (8K)"},
            {"tokens": 16000, "label": "Ultra (16K)"},
            {"tokens": 32000, "label": "Maximum (32K)"}
        ],
        "role_presets": [
            {"id": "clean_cli", "name": "⚡ Clean CLI Engineer (Scratch)", "prompt": "Behave as the standard clean CLI Claude Code tool: investigate, plan, and implement the solution directly from scratch. Do not inspect git diffs, git status, or the PocketAssistant project unless explicitly asked."},
            {"id": "full_dev", "name": "💻 Full Stack Developer", "prompt": "Investigate, plan, author clean code, write tests, and implement features cleanly from scratch."},
            {"id": "tdd_tester", "name": "🧪 TDD & Unit Testing", "prompt": "Focus strictly on writing comprehensive unit tests and verifying them."},
            {"id": "bug_fixer", "name": "🐛 Bug Fixer & Debugger", "prompt": "Analyze error traces, diagnose root causes, and apply minimal, clean fixes directly."},
            {"id": "code_reviewer", "name": "🛡️ Code Review & Audit", "prompt": "Explicitly requested code review: critically review code for bugs, edge cases, type safety, and security vulnerabilities."},
            {"id": "architect", "name": "📐 System Architect", "prompt": "Design high-level architecture, module contracts, and clean interface designs from scratch."}
        ],
        "quick_actions": [
            {"id": "run_tests", "label": "🧪 Run Unit Tests", "prompt": "cd pocket-assistant && ./gradlew testDebugUnitTest --no-daemon"},
            {"id": "build_apk", "label": "🔨 Build Debug APK", "prompt": "cd pocket-assistant && ./gradlew assembleDebug --no-daemon"},
            {"id": "git_diff", "label": "🔍 Git Status & Diff", "prompt": "git status -s && git diff --stat"},
            {"id": "env_check", "label": "📋 Check Environment", "prompt": "bash scripts/check-environment.sh"},
            {"id": "continue_task", "label": "🔄 Continue Task", "prompt": "Continue the previous task and complete the next pending step."}
        ],
        "workspaces": [
            {"id": "session", "name": "⚡ Clean Session Scratch", "subpath": ""},
            {"id": "android", "name": "pocket-assistant (Android)", "subpath": "pocket-assistant"},
            {"id": "scripts", "name": "scripts (Backend & Tools)", "subpath": "scripts"},
            {"id": "root", "name": "hybrid-workspace (Root)", "subpath": "."}
        ]
    }


DEFAULT_CLAUDE_MAX_OUTPUT_TOKENS = 32000
MIN_CLAUDE_MAX_OUTPUT_TOKENS = 1024
MAX_CLAUDE_MAX_OUTPUT_TOKENS = 128000

DEFAULT_CLAUDE_MAX_TURNS = 10
MIN_CLAUDE_MAX_TURNS = 1
MAX_CLAUDE_MAX_TURNS = 50
DEFAULT_CLAUDE_EFFORT = "low"
VALID_CLAUDE_EFFORTS = frozenset({"low", "medium", "high", "xhigh", "max"})
TIMEOUT_EXIT_CODES = frozenset({143, -15, 137, -9})
DEFAULT_LOCAL_OLLAMA_MODEL = os.environ.get('CLAUDE_DEFAULT_OLLAMA_MODEL', 'qwen2.5:7b').strip() or 'qwen2.5:7b'

SESSION_LAST_EXIT_CODES: dict[str, int] = {}
SESSION_EXIT_LOCK = threading.Lock()


def record_session_exit_code(session_id: str, exit_code: int) -> None:
    """Records the most recent exit code for a Claude session."""
    with SESSION_EXIT_LOCK:
        SESSION_LAST_EXIT_CODES[str(session_id or 'default')] = exit_code


def clear_session_exit_code(session_id: str) -> None:
    """Clears the recorded exit code for a Claude session."""
    with SESSION_EXIT_LOCK:
        SESSION_LAST_EXIT_CODES.pop(str(session_id or 'default'), None)


def should_continue_session(session_id: str, requested_continue: bool) -> bool:
    """Returns False if continuation wasn't requested or if the prior turn timed out/was killed."""
    if not requested_continue:
        return False
    with SESSION_EXIT_LOCK:
        last_code = SESSION_LAST_EXIT_CODES.get(str(session_id or 'default'))
    return last_code is None or last_code not in TIMEOUT_EXIT_CODES


def resolve_max_turns(data: dict | None = None, base_env: dict[str, str] | None = None) -> int:
    """Resolves max agentic turns: request override -> host env -> safe default, clamped to [1, 50]."""
    req_turns = _parse_positive_int(data.get("max_turns")) if isinstance(data, dict) else None
    env_source = base_env if base_env is not None else os.environ
    env_turns = _parse_positive_int(env_source.get("CLAUDE_CODE_MAX_TURNS"))
    resolved = req_turns if req_turns is not None else (
        env_turns if env_turns is not None else DEFAULT_CLAUDE_MAX_TURNS
    )
    return max(MIN_CLAUDE_MAX_TURNS, min(resolved, MAX_CLAUDE_MAX_TURNS))


def resolve_effort_level(data: dict | None = None, base_env: dict[str, str] | None = None) -> str:
    """Resolves Claude CLI --effort level: request override -> host env -> 'low'."""
    if isinstance(data, dict):
        req_effort = data.get("effort")
        if isinstance(req_effort, str):
            norm = req_effort.strip().lower()
            if norm in VALID_CLAUDE_EFFORTS:
                return norm
    env_source = base_env if base_env is not None else os.environ
    env_effort = env_source.get("CLAUDE_CODE_EFFORT")
    if isinstance(env_effort, str):
        norm = env_effort.strip().lower()
        if norm in VALID_CLAUDE_EFFORTS:
            return norm
    return DEFAULT_CLAUDE_EFFORT


def should_watchdog_terminate(
    now: float,
    start_ts: float,
    last_activity_ts: float,
    idle_timeout_secs: int,
    max_total_secs: int,
) -> tuple[bool, str]:
    """Returns (True, reason) if the task exceeded idle timeout or max total duration."""
    if now - last_activity_ts > idle_timeout_secs:
        return True, "idle"
    if now - start_ts > max_total_secs:
        return True, "max_total"
    return False, ""


def _parse_positive_int(value) -> int | None:
    """Parses a positive integer from an int or numeric string, rejecting booleans and floats."""
    if isinstance(value, bool) or isinstance(value, float) or value is None:
        return None
    if isinstance(value, int):
        return value if value > 0 else None
    if isinstance(value, str):
        try:
            parsed = int(value.strip())
            return parsed if parsed > 0 else None
        except ValueError:
            return None
    return None


def build_claude_env(data: dict | None = None, base_env: dict[str, str] | None = None) -> dict[str, str]:
    """Builds the subprocess environment for Claude Code CLI routed through local Ollama."""
    env = dict(base_env) if base_env is not None else os.environ.copy()
    home_dir = os.path.expanduser("~")
    user_local_bin = os.path.join(home_dir, ".local", "bin")

    # Point Claude Code directly to Ollama's Anthropic-compatible API (:11434)
    env["ANTHROPIC_BASE_URL"] = "http://127.0.0.1:11434"
    env["ANTHROPIC_AUTH_TOKEN"] = "ollama"
    env["ANTHROPIC_API_KEY"] = ""
    env["NO_PROXY"] = "*"
    env["PATH"] = f"{user_local_bin}:{env.get('PATH', '')}"

    # Configure CLAUDE_CODE_MAX_OUTPUT_TOKENS: request override -> host env -> safe local default
    req_tokens = _parse_positive_int(data.get("max_output_tokens")) if isinstance(data, dict) else None
    env_tokens = _parse_positive_int(env.get("CLAUDE_CODE_MAX_OUTPUT_TOKENS"))
    resolved_tokens = req_tokens if req_tokens is not None else (
        env_tokens if env_tokens is not None else DEFAULT_CLAUDE_MAX_OUTPUT_TOKENS
    )
    clamped_tokens = max(MIN_CLAUDE_MAX_OUTPUT_TOKENS, min(resolved_tokens, MAX_CLAUDE_MAX_OUTPUT_TOKENS))
    env["CLAUDE_CODE_MAX_OUTPUT_TOKENS"] = str(clamped_tokens)

    if RELAY_AUTH_TOKEN:
        env["RELAY_AUTH_TOKEN"] = RELAY_AUTH_TOKEN
    return env


def build_claude_command(prompt, data=None, workspace=None):
    """Builds the full Claude CLI command arguments list from controller options."""
    data = data or {}
    home_dir = os.path.expanduser("~")
    user_local_bin = os.path.join(home_dir, ".local", "bin")
    claude_bin = shutil.which('claude') or os.path.join(user_local_bin, 'claude')

    ws = workspace or ALLOWED_WORKSPACE

    # Base sandbox system prompt: behave like clean CLI Claude Code tool
    system_scope_rule = (
        f"You are Claude Code, an expert autonomous CLI software engineering tool. "
        f"You behave like the standard CLI Claude Code tool. "
        f"When given a request, immediately investigate, plan, and implement the solution directly from scratch for the prompt. "
        f"Do NOT review git status, diffs, git history, or staging files, and do NOT inspect or reference the PocketAssistant project or existing repo architecture unless specifically instructed by the user in the prompt. "
        f"For speed and context efficiency, NEVER run recursive 'ls -R' on the repository root or dump huge files (>300 lines) whole; use 'find -maxdepth 2' (excluding .git, .venv, build, .gradle, node_modules), 'grep', and targeted line-range reads instead. "
        f"You have full permission to create, open, read, edit, delete, and organize files strictly within '{ws}'. "
        f"SOFTWARE FACTORY AUTO-BOOTSTRAP: Whenever the user asks to start, create, or bootstrap a new Android, KMP, or Web project, ALWAYS automatically invoke rapid-scaffold (`node /Users/shahar/Workspace/Apps/hybrid-workspace/rapid-scaffold/dist/cli.js create <name> --platform <android|kmp|web> ... --yes --json`) instead of manually writing boilerplate, and automatically use snip-vault (`node /Users/shahar/Workspace/Apps/hybrid-workspace/snip-vault/dist/cli.js search|get|add ... --yes --json`) to pull reusable snippets/commands and save the new project's key build/test/run commands."
    )
    append_prompt = data.get('append_system_prompt')
    if append_prompt:
        system_scope_rule = f"{system_scope_rule}\n\n[Active Controller Role / Instruction]: {append_prompt.strip()}"

    cmd = [claude_bin, '-p', prompt]

    # Model option: pass local Ollama models (e.g. gemma4:31b, qwen2.5:7b) directly;
    # map legacy Anthropic model IDs to the fast local Ollama default (qwen2.5:7b).
    model = data.get('model')
    if model:
        model_str = str(model).strip()
        if model_str.lower().startswith('claude-') or model_str.lower() in ('sonnet', 'opus', 'haiku'):
            model_str = DEFAULT_LOCAL_OLLAMA_MODEL
        cmd.extend(['--model', model_str])

    # Permission mode & Dangerously Skip Permissions
    perm_mode = data.get('permission_mode', 'bypassPermissions')
    if perm_mode:
        cmd.extend(['--permission-mode', perm_mode])

    skip_perms = data.get('dangerously_skip_permissions', True)
    if perm_mode == 'bypassPermissions' or skip_perms:
        cmd.append('--dangerously-skip-permissions')

    # Thinking tokens option (0 = turn off, 2048, 8000, 16000, etc.)
    max_thinking = data.get('max_thinking_tokens')
    if max_thinking is not None:
        try:
            tokens_val = int(max_thinking)
            if tokens_val >= 0:
                cmd.extend(['--max-thinking-tokens', str(tokens_val)])
        except (ValueError, TypeError):
            pass

    # Continue session flag (-c / --continue)
    if data.get('continue_session'):
        cmd.append('-c')

    # Resume specific session ID
    resume_id = data.get('resume_session_id')
    if resume_id:
        cmd.extend(['--resume', str(resume_id)])

    # Output formatting, effort level, turn budget, and verbosity
    max_turns = resolve_max_turns(data)
    effort_level = resolve_effort_level(data)
    cmd.extend([
        '--effort', effort_level,
        '--max-turns', str(max_turns),
        '--output-format', 'stream-json',
        '--include-partial-messages',
        '--forward-subagent-text',
        '--verbose'
    ])

    # Clean CLI: DO NOT pass '--add-dir ALLOWED_WORKSPACE' to prevent git diffs/CLAUDE.md repo reviews

    # Append combined system prompt
    cmd.extend(['--append-system-prompt', system_scope_rule])

    return cmd


def _parse_frontmatter_field(md_path: str, field: str) -> str:
    try:
        with open(md_path, "r", encoding="utf-8", errors="ignore") as f:
            head = f.read(1500)
        if head.startswith("---"):
            end_idx = head.find("---", 3)
            if end_idx != -1:
                fm = head[3:end_idx]
                m = re.search(rf"^{field}\s*:\s*(.+)$", fm, re.MULTILINE)
                if m:
                    return m.group(1).strip().strip('"').strip("'")
    except Exception:
        pass
    return ""

def read_workspace_file(requested_path: str, max_bytes: int = 256_000) -> tuple[int, dict]:
    """Safely reads a UTF-8 text file strictly inside ALLOWED_WORKSPACE (read-only)."""
    raw = (requested_path or "").strip()
    if not raw:
        return 400, {"error": "Missing 'path' query parameter"}

    workspace_real = os.path.realpath(ALLOWED_WORKSPACE)
    candidates = []
    if os.path.isabs(raw):
        candidates.append(raw)
    else:
        cleaned = raw.lstrip("./")
        candidates.append(os.path.join(workspace_real, cleaned))
        candidates.append(os.path.join(workspace_real, "pocket-assistant", cleaned))
        candidates.append(os.path.join(workspace_real, "scripts", cleaned))

    resolved_target = None
    for cand in candidates:
        real_cand = os.path.realpath(cand)
        if (real_cand == workspace_real or real_cand.startswith(workspace_real + os.sep)) and os.path.isfile(real_cand):
            resolved_target = real_cand
            break

    # Fallback: match by suffix / basename inside workspace (excluding build/.git/node_modules)
    if resolved_target is None and not os.path.isabs(raw):
        needle = raw.lstrip("./").replace("\\", "/")
        skip_dirs = {".git", "build", ".gradle", "node_modules", "__pycache__", ".idea", "dist"}
        for root, dirs, files in os.walk(workspace_real):
            dirs[:] = [d for d in dirs if d not in skip_dirs]
            for fname in files:
                full = os.path.join(root, fname)
                rel = os.path.relpath(full, workspace_real).replace("\\", "/")
                if rel == needle or rel.endswith("/" + needle) or fname == needle:
                    real_full = os.path.realpath(full)
                    if real_full.startswith(workspace_real + os.sep):
                        resolved_target = real_full
                        break
            if resolved_target is not None:
                break

    if resolved_target is None:
        return 404, {"error": f"File not found inside workspace: {raw}"}

    if not (resolved_target == workspace_real or resolved_target.startswith(workspace_real + os.sep)):
        return 403, {"error": "Access denied: path is outside workspace sandbox"}

    try:
        file_size = os.path.getsize(resolved_target)
        with open(resolved_target, "rb") as f:
            raw_bytes = f.read(max_bytes + 1)
        if b"\x00" in raw_bytes[:8192]:
            return 415, {"error": "Binary file cannot be opened in text reader"}
        truncated = len(raw_bytes) > max_bytes
        if truncated:
            raw_bytes = raw_bytes[:max_bytes]
        text = raw_bytes.decode("utf-8", errors="replace")
        rel_path = os.path.relpath(resolved_target, workspace_real).replace("\\", "/")
        return 200, {
            "path": resolved_target,
            "relative_path": rel_path,
            "content": text,
            "size_bytes": file_size,
            "line_count": len(text.splitlines()),
            "truncated": truncated,
        }
    except Exception as e:
        return 500, {"error": f"Failed to read file: {e}"}


def get_claude_slash_commands():
    """Collects built-in Claude Code slash commands, workspace skills, custom commands, and agents."""
    commands = [
        {"command": "/plan", "label": "Plan", "description": "Enter planning mode before editing", "category": "command"},
        {"command": "/review", "label": "Review", "description": "Review code or pull request changes", "category": "command"},
        {"command": "/compact", "label": "Compact", "description": "Compact conversation context", "category": "command"},
        {"command": "/clear", "label": "Clear", "description": "Clear conversation history", "category": "command"},
        {"command": "/status", "label": "Status", "description": "Show session and workspace status", "category": "command"},
        {"command": "/init", "label": "Init", "description": "Initialize project CLAUDE.md guide", "category": "command"},
        {"command": "/doctor", "label": "Doctor", "description": "Check Claude Code health and setup", "category": "command"},
        {"command": "/cost", "label": "Cost", "description": "Show token usage and session cost", "category": "command"},
        {"command": "/memory", "label": "Memory", "description": "Inspect or edit Claude memory", "category": "command"},
        {"command": "/model", "label": "Model", "description": "Switch or inspect active model", "category": "command"},
        {"command": "/help", "label": "Help", "description": "Show available Claude Code commands", "category": "command"},
    ]
    seen = {c["command"] for c in commands}

    skill_dirs = [
        os.path.join(ALLOWED_WORKSPACE, ".agents", "skills"),
        os.path.join(ALLOWED_WORKSPACE, ".claude", "skills"),
        os.path.expanduser("~/.claude/skills"),
    ]
    for sdir in skill_dirs:
        if os.path.isdir(sdir):
            for entry in sorted(os.listdir(sdir)):
                skill_md = os.path.join(sdir, entry, "SKILL.md")
                if os.path.isfile(skill_md):
                    cmd = f"/{entry}"
                    if cmd not in seen:
                        seen.add(cmd)
                        desc = _parse_frontmatter_field(skill_md, "description") or f"Run {entry} skill"
                        commands.append({"command": cmd, "label": entry, "description": desc[:100], "category": "skill"})

    cmd_dirs = [
        (os.path.join(ALLOWED_WORKSPACE, ".claude", "commands"), "command"),
        (os.path.expanduser("~/.claude/commands"), "command"),
        (os.path.join(ALLOWED_WORKSPACE, ".claude", "agents"), "agent"),
        (os.path.expanduser("~/.claude/agents"), "agent"),
    ]
    for cdir, cat in cmd_dirs:
        if os.path.isdir(cdir):
            for fname in sorted(os.listdir(cdir)):
                if fname.endswith(".md"):
                    slug = fname[:-3]
                    cmd = f"/{slug}"
                    if cmd not in seen:
                        seen.add(cmd)
                        fpath = os.path.join(cdir, fname)
                        desc = _parse_frontmatter_field(fpath, "description") or f"Invoke {slug} {cat}"
                        commands.append({"command": cmd, "label": slug, "description": desc[:100], "category": cat})

    return {"commands": commands}

class ClaudeRelayHandler(http.server.BaseHTTPRequestHandler):
    protocol_version = "HTTP/1.1"

    def setup(self):
        super().setup()
        try:
            self.connection.setsockopt(socket.IPPROTO_TCP, socket.TCP_NODELAY, 1)
        except Exception:
            pass

    def _send_cors_headers(self):
        self.send_header('Access-Control-Allow-Origin', CORS_ORIGIN)
        self.send_header('Access-Control-Allow-Methods', 'GET, POST, HEAD, OPTIONS')
        self.send_header('Access-Control-Allow-Headers', 'Content-Type, Authorization, anthropic-version, x-api-key')

    def _require_auth(self) -> bool:
        """Verifies Bearer token auth when RELAY_AUTH_TOKEN is configured. Sends 401 and returns False on failure."""
        if is_authorized(self.headers.get('Authorization'), RELAY_AUTH_TOKEN):
            return True
        body = json.dumps({'error': 'Unauthorized: invalid or missing Bearer token'}).encode('utf-8')
        self.send_response(401)
        self.send_header('Content-Type', 'application/json')
        self.send_header('Content-Length', str(len(body)))
        self.send_header('WWW-Authenticate', 'Bearer')
        self._send_cors_headers()
        self.end_headers()
        self.wfile.write(body)
        return False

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

    def _send_json_response(self, status_code, payload):
        body = json.dumps(payload).encode('utf-8')
        self.send_response(status_code)
        self.send_header('Content-Type', 'application/json')
        self.send_header('Content-Length', str(len(body)))
        self._send_cors_headers()
        self.end_headers()
        self.wfile.write(body)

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
            user_claude = os.path.join(os.path.expanduser("~"), ".local", "bin", "claude")
            claude_installed = (shutil.which('claude') is not None) or os.path.exists(user_claude)
            response = {
                'status': 'online',
                'claude_available': claude_installed,
                'default_workspace': ALLOWED_WORKSPACE,
                'workspace_restricted': True,
                'auth_required': bool(RELAY_AUTH_TOKEN)
            }
            body = json.dumps(response).encode('utf-8')
            self.send_response(200)
            self.send_header('Content-Type', 'application/json')
            self.send_header('Content-Length', str(len(body)))
            self._send_cors_headers()
            self.end_headers()
            self.wfile.write(body)
            return

        if not self._require_auth():
            return
        if self.path in ('/api/claude/options', '/api/claude/config'):
            info = get_claude_controller_options()
            body = json.dumps(info).encode('utf-8')
            self.send_response(200)
            self.send_header('Content-Type', 'application/json')
            self.send_header('Content-Length', str(len(body)))
            self._send_cors_headers()
            self.end_headers()
            self.wfile.write(body)
        elif self.path == '/api/approvals/pending':
            self._send_json_response(200, get_pending_approvals())
        elif self.path.startswith('/api/approvals/status/'):
            req_id = self.path[len('/api/approvals/status/'):].split('?', 1)[0].strip('/')
            entry = get_approval_status(req_id)
            if entry is None:
                self._send_json_response(404, {"error": "Approval request not found"})
            else:
                self._send_json_response(200, entry)
        elif self.path.startswith('/api/files/read'):
            parsed_url = urllib.parse.urlparse(self.path)
            qs = urllib.parse.parse_qs(parsed_url.query)
            req_path = qs.get('path', [''])[0]
            status_code, payload = read_workspace_file(req_path)
            self._send_json_response(status_code, payload)
        elif self.path == '/api/claude/commands':
            info = get_claude_slash_commands()
            body = json.dumps(info).encode('utf-8')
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
        elif self.path in ('/api/plan', '/api/tasks', '/api/master-plan'):
            plan_content = ""
            tasks_content = ""
            if os.path.exists(MASTER_PLAN_FILE):
                try:
                    with open(MASTER_PLAN_FILE, 'r', encoding='utf-8') as f:
                        plan_content = f.read()
                except Exception:
                    pass
            if os.path.exists(TASKS_FILE):
                try:
                    with open(TASKS_FILE, 'r', encoding='utf-8') as f:
                        tasks_content = f.read()
                except Exception:
                    pass
            with TASK_LOCK:
                is_running = ACTIVE_TASK.get('is_running', False)
                active_step = ACTIVE_TASK.get('active_step', '')
                active_tool = ACTIVE_TASK.get('active_tool', '')
            response = {
                'status': 'ok',
                'master_plan': plan_content,
                'tasks': tasks_content,
                'is_running': is_running,
                'active_step': active_step,
                'active_tool': active_tool
            }
            body = json.dumps(response).encode('utf-8')
            self.send_response(200)
            self.send_header('Content-Type', 'application/json')
            self.send_header('Content-Length', str(len(body)))
            self._send_cors_headers()
            self.end_headers()
            self.wfile.write(body)
        elif self.path in ('/apk', '/download', '/pocket', '/PocketAssistant.apk'):
            apk_path = os.path.join(ALLOWED_WORKSPACE, 'PocketAssistant.apk')
            if not os.path.exists(apk_path):
                apk_path = os.path.join(ALLOWED_WORKSPACE, 'PocketAssistant.apk')
            if not os.path.exists(apk_path):
                apk_path = os.path.join(ALLOWED_WORKSPACE, 'pocket-assistant', 'app', 'build', 'outputs', 'apk', 'debug', 'app-debug.apk')
            if os.path.exists(apk_path):
                with open(apk_path, 'rb') as f:
                    apk_bytes = f.read()
                self.send_response(200)
                self.send_header('Content-Type', 'application/vnd.android.package-archive')
                self.send_header('Content-Disposition', 'attachment; filename="PocketAssistant.apk"')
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
        elif self.path.startswith('/api/tts/voices'):
            self.handle_tts_voices()
        elif self.path.startswith('/api/tts'):
            self.handle_tts_get()
        else:
            not_found = b'{"error": "Not Found"}'
            self.send_response(404)
            self.send_header('Content-Type', 'application/json')
            self.send_header('Content-Length', str(len(not_found)))
            self._send_cors_headers()
            self.end_headers()
            self.wfile.write(not_found)

    def handle_tts_voices(self):
        voices_info = {
            "default_male_hebrew": tts_service.VOICE_HEBREW_MALE,
            "default_male_english": tts_service.VOICE_ENGLISH_MALE_DEFAULT,
            "studio_male_english": tts_service.VOICE_ENGLISH_MALE_STUDIO,
            "voices": [
                {"id": "auto", "displayName": "✨ Auto-Detect (Avri / Guy)", "lang": "auto", "gender": "Male", "isNeural": True},
                {"id": tts_service.VOICE_HEBREW_MALE, "displayName": "🇮🇱 עברית - אברי (Avri Male)", "lang": "he", "gender": "Male", "isNeural": True},
                {"id": tts_service.VOICE_ENGLISH_MALE_DEFAULT, "displayName": "🇺🇸 English - Guy (Natural Male)", "lang": "en", "gender": "Male", "isNeural": True},
                {"id": tts_service.VOICE_ENGLISH_MALE_STUDIO, "displayName": "🇺🇸 English - Christopher (Studio Male)", "lang": "en", "gender": "Male", "isNeural": True},
            ]
        }
        body = json.dumps(voices_info).encode('utf-8')
        self.send_response(200)
        self.send_header('Content-Type', 'application/json')
        self.send_header('Content-Length', str(len(body)))
        self._send_cors_headers()
        self.end_headers()
        self.wfile.write(body)

    def handle_tts_get(self):
        parsed = urllib.parse.urlparse(self.path)
        qs = urllib.parse.parse_qs(parsed.query)
        text = qs.get('text', [''])[0].strip()
        voice = qs.get('voice', [None])[0]
        rate = qs.get('rate', ['+0%'])[0]
        pitch = qs.get('pitch', ['+0Hz'])[0]

        if not text:
            err = b'{"error": "Missing required \'text\' query parameter"}'
            self.send_response(400)
            self.send_header('Content-Type', 'application/json')
            self.send_header('Content-Length', str(len(err)))
            self._send_cors_headers()
            self.end_headers()
            self.wfile.write(err)
            return

        try:
            audio_bytes = tts_service.synthesize_speech(text, voice=voice, rate=rate, pitch=pitch)
            self.send_response(200)
            self.send_header('Content-Type', 'audio/mpeg')
            self.send_header('Content-Length', str(len(audio_bytes)))
            self.send_header('Cache-Control', 'public, max-age=86400')
            self._send_cors_headers()
            self.end_headers()
            self.wfile.write(audio_bytes)
        except Exception as e:
            err = json.dumps({"error": f"TTS synthesis failed: {str(e)}"}).encode('utf-8')
            self.send_response(500)
            self.send_header('Content-Type', 'application/json')
            self.send_header('Content-Length', str(len(err)))
            self._send_cors_headers()
            self.end_headers()
            self.wfile.write(err)

    def handle_tts_post(self):
        content_length = int(self.headers.get('Content-Length', 0))
        raw_body = self.rfile.read(content_length)
        try:
            payload = json.loads(raw_body.decode('utf-8'))
        except Exception:
            payload = {}

        text = str(payload.get('text', '')).strip()
        voice = payload.get('voice')
        rate = str(payload.get('rate', '+0%'))
        pitch = str(payload.get('pitch', '+0Hz'))

        if not text:
            err = b'{"error": "Missing or empty \'text\' in JSON payload"}'
            self.send_response(400)
            self.send_header('Content-Type', 'application/json')
            self.send_header('Content-Length', str(len(err)))
            self._send_cors_headers()
            self.end_headers()
            self.wfile.write(err)
            return

        try:
            audio_bytes = tts_service.synthesize_speech(text, voice=voice, rate=rate, pitch=pitch)
            self.send_response(200)
            self.send_header('Content-Type', 'audio/mpeg')
            self.send_header('Content-Length', str(len(audio_bytes)))
            self.send_header('Cache-Control', 'public, max-age=86400')
            self._send_cors_headers()
            self.end_headers()
            self.wfile.write(audio_bytes)
        except Exception as e:
            err = json.dumps({"error": f"TTS synthesis failed: {str(e)}"}).encode('utf-8')
            self.send_response(500)
            self.send_header('Content-Type', 'application/json')
            self.send_header('Content-Length', str(len(err)))
            self._send_cors_headers()
            self.end_headers()
            self.wfile.write(err)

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

        # Check if user is asking for sources / where info was found
        asking_for_source = is_asking_for_source(last_user_prompt)

        # If user is asking where previous information was found and we have cached search results:
        if asking_for_source and LAST_SEARCH_CONTEXT.get("search_md"):
            is_heb = web_search_engine.is_hebrew_text(last_user_prompt)
            if is_heb:
                system_instruction = (
                    f"תאריך נוכחי: {current_date_str}. שנת 2026.\n"
                    f"המשתמש שואל מאיפה המידע הקודם הגיע או מאיזה אתר/קישור. "
                    f"ענה בקצרה בעברית בלבד וציין בצורה ישירה את שם האתר, המקור והקישור המדויק מתוצאות החיפוש שלהלן:\n\n"
                    f"{LAST_SEARCH_CONTEXT['search_md']}"
                )
            else:
                system_instruction = (
                    f"Current Date: {current_date_str}. The year is 2026.\n"
                    f"The user is asking where the previous information came from or for the source/website/link. "
                    f"State the exact website name, publisher, and URL directly from the search results below:\n\n"
                    f"{LAST_SEARCH_CONTEXT['search_md']}"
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

        # If user explicitly asked to search OR asked about current/latest/recent info:
        if should_auto_search:
            clean_q = clean_search_query(last_user_prompt)
            is_heb = web_search_engine.is_hebrew_text(last_user_prompt)

            search_res = web_search_engine.search(clean_q, max_results=4)
            search_md = web_search_engine.format_search_results_markdown(clean_q, search_res)

            # Cache search results for possible source follow-up questions
            LAST_SEARCH_CONTEXT["query"] = clean_q
            LAST_SEARCH_CONTEXT["search_md"] = search_md
            LAST_SEARCH_CONTEXT["timestamp"] = time.time()

            if is_heb:
                system_instruction = (
                    f"תאריך נוכחי: {current_date_str}. שנת 2026.\n"
                    f"להלן תוצאות חיפוש עדכניות מהרשת שיעזרו לך לענות למשתמש.\n"
                    f"כללים מחייבים לתשובה:\n"
                    f"1. התשובה חייבת להיות קצרה, ישירה ומדויקת ביותר (1-2 משפטים בלבד או נקודות קצרות).\n"
                    f"2. לעולם אל תסביר או תציין מאיפה המידע הגיע! אל תזכיר שמות של אתרים, אל תשים קישורים (URLs), ואל תגיד 'לפי תוצאות החיפוש' או 'על פי'.\n"
                    f"3. ספק אך ורק את התשובה העובדתית עצמה בעברית. תן מקור או שם אתר אך ורק אם המשתמש שואל על כך במפורש.\n"
                    f"4. ללא פתיחים, ללא מילות נימוס מיותרות וללא שאלות סיום בסגנון 'האם יש עוד משהו שתרצה לדעת'.\n\n"
                    f"{search_md}"
                )
            else:
                system_instruction = (
                    f"Current Date: {current_date_str}. The current year is 2026.\n"
                    f"You have access to live web search results below to answer the user's question.\n"
                    f"STRICT RULES:\n"
                    f"1. Your response MUST be SMALL, DIRECT, and ACCURATE (1-2 sentences maximum, or very short bullet points).\n"
                    f"2. DO NOT mention or explain where the information was found (do NOT name websites, do NOT cite URLs, and do NOT say 'Based on search results' or 'According to...').\n"
                    f"3. Provide ONLY the direct factual answer itself. Only give sources or website names if the user explicitly asks for them.\n"
                    f"4. DO NOT add conversational fluff, pleasantries, or closing questions (e.g. 'Is there anything else...').\n\n"
                    f"{search_md}"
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
                    search_res = web_search_engine.search(query, max_results=4)
                    search_md = web_search_engine.format_search_results_markdown(query, search_res)
                    LAST_SEARCH_CONTEXT["query"] = query
                    LAST_SEARCH_CONTEXT["search_md"] = search_md
                    LAST_SEARCH_CONTEXT["timestamp"] = time.time()
                    tool_results.append(search_md)

                elif name == "fetch_web_page":
                    url = args.get("url", "")
                    page_text = web_search_engine.fetch_page_text(url, max_chars=3000)
                    tool_results.append(page_text)

            # Pass tool results back to Ollama and stream final response with date grounding and concise format
            combined_content = "\n\n".join(tool_results)

            if is_asking_for_source(last_user_prompt):
                round2_instruction = (
                    f"Current Date: {current_date_str}. The current year is 2026.\n"
                    f"The user is asking where the information came from or for the source/website/link.\n"
                    f"State the exact website name, publisher, and URL directly from the search results above."
                )
            else:
                round2_instruction = (
                    f"Current Date: {current_date_str}. The current year is 2026.\n"
                    f"Use the search results above to answer accurately.\n"
                    f"STRICT RULES:\n"
                    f"1. Your response MUST be SMALL, DIRECT, and ACCURATE (1-2 sentences maximum, or very short bullet points).\n"
                    f"2. DO NOT mention or explain where the information was found (do NOT name websites, do NOT cite URLs, and do NOT say 'Based on search results' or 'According to...').\n"
                    f"3. Provide ONLY the direct factual answer itself. Only give sources or website names if the user explicitly asks for them.\n"
                    f"4. DO NOT add conversational fluff, pleasantries, or closing questions (e.g. 'Is there anything else...')."
                )

            round2_msgs = [
                {"role": "system", "content": round2_instruction}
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
            client_ip = self.client_address[0] if self.client_address else ''
            if client_ip not in ('127.0.0.1', '::1') and not self._require_auth():
                return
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
        elif not self._require_auth():
            return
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

        # 2.5 Session Cleanup & Reset Endpoints
        elif self.path in ('/api/claude/session/close', '/api/claude/session/clear'):
            content_length = int(self.headers.get('Content-Length', 0))
            data = {}
            if content_length > 0:
                try:
                    data = json.loads(self.rfile.read(content_length).decode('utf-8'))
                except Exception:
                    data = {}
            sess_id = data.get('session_id')
            clear_all = data.get('all', False)
            if clear_all or not sess_id:
                cleanup_all_sessions()
            else:
                cleanup_session(sess_id)
            res = {"status": "ok", "message": "Session cleaned and laptop terminal closed"}
            body = json.dumps(res).encode('utf-8')
            self.send_response(200)
            self.send_header('Content-Type', 'application/json')
            self.send_header('Content-Length', str(len(body)))
            self._send_cors_headers()
            self.end_headers()
            self.wfile.write(body)

        # 2.5 Interactive Permission Approvals
        elif self.path == '/api/approvals/request':
            content_length = int(self.headers.get('Content-Length', 0))
            if content_length <= 0:
                self._send_json_response(400, {"error": "Missing request body"})
                return
            try:
                data = json.loads(self.rfile.read(content_length).decode('utf-8'))
            except Exception as e:
                self._send_json_response(400, {"error": f"Invalid JSON: {e}"})
                return
            action = str(data.get("action", "")).strip()
            if not action:
                self._send_json_response(400, {"error": "Missing action"})
                return
            entry = create_approval_request(
                action=action,
                details=data.get("details", ""),
                session_id=data.get("session_id", "")
            )
            self._send_json_response(200, entry)

        elif self.path.startswith('/api/approvals/respond/'):
            req_id = self.path[len('/api/approvals/respond/'):].split('?', 1)[0].strip('/')
            content_length = int(self.headers.get('Content-Length', 0))
            if content_length <= 0:
                self._send_json_response(400, {"error": "Missing request body"})
                return
            try:
                data = json.loads(self.rfile.read(content_length).decode('utf-8'))
            except Exception as e:
                self._send_json_response(400, {"error": f"Invalid JSON: {e}"})
                return
            if "approved" in data:
                approved = bool(data["approved"])
            elif "decision" in data:
                decision = str(data["decision"]).strip().lower()
                if decision not in ("approved", "approve", "declined", "decline", "denied", "deny"):
                    self._send_json_response(400, {"error": f"Invalid decision: {decision}"})
                    return
                approved = decision in ("approved", "approve")
            else:
                self._send_json_response(400, {"error": "Missing approved or decision field"})
                return
            updated = respond_to_approval(req_id, approved=approved, reason=data.get("reason", ""))
            if updated is None:
                self._send_json_response(404, {"error": "Approval request not found"})
                return
            self._send_json_response(200, {"status": updated["status"], "request": updated})

        # 2.6 Neural Text-To-Speech Synthesis
        elif self.path.startswith('/api/tts'):
            self.handle_tts_post()

        # 3. Claude Code Task Streamer (Clean Scratch Sandbox with live flow & terminal events)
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

            session_id = data.get('session_id') or str(uuid.uuid4())[:8]
            open_terminal = data.get('open_terminal', True)
            clean_id = re.sub(r'[^a-zA-Z0-9_\-]', '_', str(session_id or 'default'))
            # Multi-tasking investigation or small ephemeral task: auto-close its terminal when done
            close_on_finish = (
                bool(data.get('close_on_finish', False))
                or bool(data.get('is_subtask', False))
                or str(data.get('task_type', '')).lower() in ('investigation', 'subtask', 'temporary', 'ephemeral')
                or any(clean_id.startswith(p) for p in ('subtask_', 'investigate_', 'investigation_', 'temp_'))
            )

            # STRICT SANDBOX ENFORCEMENT: Scope workspace cleanly.
            # Default is the dedicated session scratch folder so all plans, tasks, CLAUDE.md and output
            # are confined inside scratch/sessions/<session_id>/ and never pollute the root workspace.
            requested_ws = data.get('workspace')
            session_dir = get_session_dir(session_id)
            if requested_ws and requested_ws.strip():
                req_strip = requested_ws.strip()
                if req_strip in ('.', 'root', 'hybrid-workspace'):
                    workspace = ALLOWED_WORKSPACE
                else:
                    abs_ws = os.path.abspath(os.path.join(ALLOWED_WORKSPACE, req_strip) if not os.path.isabs(req_strip) else req_strip)
                    if abs_ws.startswith(ALLOWED_WORKSPACE) and os.path.isdir(abs_ws):
                        workspace = abs_ws
                    else:
                        workspace = session_dir
            else:
                workspace = session_dir

            # Auto-skip -c if the previous turn in this session timed out / was killed,
            # so follow-up prompts don't hang re-prefilling a poisoned/bloated context.
            requested_continue = bool(data.get('continue_session'))
            effective_continue = should_continue_session(session_id, requested_continue)
            effective_data = data
            if requested_continue and not effective_continue:
                effective_data = dict(data)
                effective_data['continue_session'] = False
                print(f"[Claude Relay] Skipping -c for session '{session_id}' because previous turn timed out.")

            # Determine command and setup local Ollama environment for Claude Code
            cmd = build_claude_command(prompt, data=effective_data, workspace=workspace)
            env = build_claude_env(data=effective_data)

            print(f"[Claude Relay] Starting task: {prompt[:80]} (workspace: {workspace}, session: {session_id})")

            # Initialize synchronized master plan and tasks files in session scratch folder
            init_master_plan(prompt, workspace, session_id=session_id)

            # Optionally open laptop terminal window on macOS to show live activity
            if open_terminal:
                open_laptop_terminal(session_id, prompt, workspace)

            def append_session_log(text):
                try:
                    with open(get_session_log_file(session_id), 'a', encoding='utf-8') as lf:
                        lf.write(text)
                except Exception:
                    pass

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
            done_event_sent = False
            accumulated_stdout = ""
            final_result_summary = ""
            last_assistant_text = ""
            executed_tools = []
            has_streamed_deltas = False
            has_turn_deltas = False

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
                # Send start event with full CLI controller options
                start_evt = json.dumps({
                    'type': 'start',
                    'command': ' '.join(cmd[:6]),
                    'workspace': workspace,
                    'sandbox': 'hybrid-workspace only',
                    'session_id': session_id,
                    'model': data.get('model', 'default'),
                    'permission_mode': data.get('permission_mode', 'bypassPermissions'),
                    'thinking_tokens': data.get('max_thinking_tokens'),
                    'continue_session': bool(data.get('continue_session'))
                })
                if not send_sse(start_evt):
                    return

                trimmed_cmd = prompt.strip().lower()
                if trimmed_cmd in ("/status", "/help", "/clear"):
                    if trimmed_cmd == "/status":
                        ts_ip = get_tailscale_ip() or "N/A"
                        proc_info = get_system_process_info()
                        active_svcs = ", ".join(
                            f"{p.get('label') or p.get('name') or p.get('id', 'service')} ({p.get('status', 'unknown')})"
                            for p in proc_info.get("processes", [])
                        )
                        quick_reply = (
                            f"Session: {session_id}\n"
                            f"Workspace: {workspace}\n"
                            f"Model: {data.get('model', 'default')}\n"
                            f"Mode: {data.get('permission_mode', 'bypassPermissions')}\n"
                            f"Tailscale Relay: http://{ts_ip}:{PORT}\n"
                            f"Services: {active_svcs}"
                        )
                    elif trimmed_cmd == "/help":
                        cmds = get_claude_slash_commands().get("commands", [])
                        lines = ["Available slash commands & skills:"]
                        for c in cmds:
                            lines.append(f"- {c['command']} ({c['category']}): {c['description']}")
                        quick_reply = "\n".join(lines)
                    else:
                        cleanup_session(session_id)
                        quick_reply = f"Session '{session_id}' cleared."

                    append_session_log(quick_reply + "\n")
                    send_sse(json.dumps({'type': 'stdout', 'text': quick_reply}))
                    send_sse(json.dumps({'type': 'done', 'exit_code': 0, 'result': quick_reply}))
                    done_event_sent = True
                    self.close_connection = True
                    return

                append_session_log(f"> Command: {' '.join(cmd[:8])}...\n\n")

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

                # Anti-Hang Inactivity Watchdog Thread (idle timeout: 30s to 3600s, default 600s;
                # resets whenever Claude emits tool/token output, with an absolute upper ceiling).
                raw_timeout = data.get('timeout_seconds', 600)
                try:
                    WATCHDOG_TIMEOUT_SECS = max(30, min(int(raw_timeout), 3600))
                except Exception:
                    WATCHDOG_TIMEOUT_SECS = 600
                MAX_TOTAL_TASK_SECS = min(max(WATCHDOG_TIMEOUT_SECS * 3, 1800), 3600)
                last_activity_ts = [time.time()]

                def watchdog_loop():
                    start_t = time.time()
                    while not client_disconnected.is_set() and process.poll() is None:
                        time.sleep(2)
                        expired, reason = should_watchdog_terminate(
                            time.time(),
                            start_t,
                            last_activity_ts[0],
                            WATCHDOG_TIMEOUT_SECS,
                            MAX_TOTAL_TASK_SECS,
                        )
                        if expired:
                            if reason == "idle":
                                print(f"[Claude Relay] Watchdog: Task idle for >{WATCHDOG_TIMEOUT_SECS}s. Terminating.")
                            else:
                                print(f"[Claude Relay] Watchdog: Task exceeded max total duration ({MAX_TOTAL_TASK_SECS}s). Terminating.")
                            try:
                                process.terminate()
                                time.sleep(1)
                                if process.poll() is None:
                                    process.kill()
                            except Exception:
                                pass
                            break

                watchdog_thread = threading.Thread(target=watchdog_loop, daemon=True)
                watchdog_thread.start()

                for line in iter(process.stdout.readline, ''):
                    if client_disconnected.is_set():
                        try:
                            process.terminate()
                        except Exception:
                            pass
                        break
                    if not line:
                        break
                    last_activity_ts[0] = time.time()

                    # Parse stream-json output
                    evt_obj = None
                    trimmed = line.strip()
                    if trimmed.startswith('{') and trimmed.endswith('}'):
                        try:
                            evt_obj = json.loads(trimmed)
                        except Exception:
                            evt_obj = None

                    if isinstance(evt_obj, dict):
                        evt_type = evt_obj.get("type")

                        # 1. Stream events (token deltas and block starts)
                        if evt_type == "stream_event":
                            nested = evt_obj.get("event", {})
                            ntype = nested.get("type")
                            if ntype == "message_start":
                                has_turn_deltas = False
                            elif ntype == "content_block_delta":
                                delta = nested.get("delta", {})
                                dtype = delta.get("type")
                                if dtype == "text_delta":
                                    delta_text = delta.get("text", "")
                                    accumulated_stdout += delta_text
                                    has_streamed_deltas = True
                                    has_turn_deltas = True
                                    append_session_log(delta_text)
                                    send_sse(json.dumps({'type': 'stdout', 'text': delta_text}))
                                elif dtype == "thinking_delta":
                                    thinking_text = delta.get("thinking", "")
                                    with TASK_LOCK:
                                        ACTIVE_TASK["active_tool"] = "Sequential Reasoning"
                                        ACTIVE_TASK["active_step"] = "Reasoning & Analyzing Plan"
                                    send_sse(json.dumps({
                                        'type': 'thinking',
                                        'thinking': thinking_text,
                                        'text': thinking_text
                                    }))
                            elif ntype == "content_block_start":
                                cb = nested.get("content_block", {})
                                cb_type = cb.get("type")
                                if cb_type == "thinking":
                                    with TASK_LOCK:
                                        ACTIVE_TASK["active_tool"] = "Sequential Reasoning"
                                        ACTIVE_TASK["active_step"] = "Formulating Plan"
                                    send_sse(json.dumps({
                                        'type': 'flow_step',
                                        'tool': 'Sequential Reasoning',
                                        'step': 'Formulating plan...',
                                        'agent': 'Claude Code'
                                    }))
                                    record_plan_step("Sequential Reasoning", "Analyzing task and forming solution", session_id=session_id)
                                elif cb_type == "tool_use":
                                    tname = cb.get("name", "Tool")
                                    tinput = cb.get("input", {})
                                    input_str = json.dumps(tinput) if isinstance(tinput, (dict, list)) else str(tinput)
                                    executed_tools.append(f"{tname}: {input_str[:80]}")
                                    append_session_log(f"\n[Tool: {tname}] {input_str[:120]}\n")
                                    with TASK_LOCK:
                                        ACTIVE_TASK["active_tool"] = tname
                                        ACTIVE_TASK["active_step"] = f"Executing {tname}"
                                    send_sse(json.dumps({
                                        'type': 'tool_use',
                                        'tool': tname,
                                        'tool_name': tname,
                                        'tool_input': input_str[:300]
                                    }))
                                    send_sse(json.dumps({
                                        'type': 'flow_step',
                                        'tool': tname,
                                        'step': f"Calling {tname}",
                                        'agent': 'Claude Code'
                                    }))
                                    record_plan_step(tname, f"Executing {tname}", input_str[:120], session_id=session_id)
                            elif ntype == "tool_use":
                                tname = nested.get("name", "Tool")
                                tinput = nested.get("input", {})
                                input_str = json.dumps(tinput) if isinstance(tinput, (dict, list)) else str(tinput)
                                executed_tools.append(f"{tname}: {input_str[:80]}")
                                append_session_log(f"\n[Tool: {tname}] {input_str[:120]}\n")
                                with TASK_LOCK:
                                    ACTIVE_TASK["active_tool"] = tname
                                    ACTIVE_TASK["active_step"] = f"Running {tname}"
                                send_sse(json.dumps({
                                    'type': 'tool_use',
                                    'tool': tname,
                                    'tool_name': tname,
                                    'tool_input': input_str[:300]
                                }))
                                send_sse(json.dumps({
                                    'type': 'flow_step',
                                    'tool': tname,
                                    'step': f"Running {tname}",
                                    'agent': 'Claude Code'
                                }))
                                record_plan_step(tname, f"Running {tname}", input_str[:120], session_id=session_id)

                        # 2. Assistant messages with text or tool_use
                        elif evt_type == "assistant":
                            msg = evt_obj.get("message", {})
                            content_arr = msg.get("content", [])
                            for item in content_arr:
                                if isinstance(item, dict):
                                    if item.get("type") == "text":
                                        txt = item.get("text", "")
                                        if txt.strip():
                                            last_assistant_text = txt
                                            if not has_turn_deltas and not accumulated_stdout.endswith(txt):
                                                sep = "\n\n" if accumulated_stdout and not accumulated_stdout.endswith("\n") else ""
                                                chunk = f"{sep}{txt}"
                                                accumulated_stdout += chunk
                                                append_session_log(chunk)
                                                send_sse(json.dumps({'type': 'stdout', 'text': chunk}))
                                    elif item.get("type") == "tool_use":
                                        tname = item.get("name", "Tool")
                                        tinput = item.get("input", {})
                                        input_str = json.dumps(tinput) if isinstance(tinput, (dict, list)) else str(tinput)
                                        executed_tools.append(f"{tname}: {input_str[:80]}")
                                        append_session_log(f"\n[Tool: {tname}] {input_str[:120]}\n")
                                        send_sse(json.dumps({
                                            'type': 'tool_use',
                                            'tool': tname,
                                            'tool_name': tname,
                                            'tool_input': input_str[:300]
                                        }))
                                        record_plan_step(tname, f"Tool {tname}", input_str[:120], session_id=session_id)
                            has_turn_deltas = False

                        # 3. Subagent text or parent_tool_use_id
                        elif evt_obj.get("parent_tool_use_id"):
                            subagent_id = str(evt_obj.get("parent_tool_use_id"))[:8]
                            agent_name = f"Subagent ({subagent_id})"
                            append_session_log(f"\n[Subagent: {agent_name}]\n")
                            send_sse(json.dumps({
                                'type': 'subagent',
                                'subagent': agent_name,
                                'step': 'Subagent task in progress'
                            }))
                            record_plan_step(agent_name, "Subagent working...", session_id=session_id)

                        # 4. Result event
                        elif evt_type == "result":
                            final_res = evt_obj.get("result", "")
                            if final_res:
                                final_result_summary = final_res
                                if final_res.strip() and final_res.strip() not in accumulated_stdout:
                                    sep = "\n\n" if accumulated_stdout and not accumulated_stdout.endswith("\n") else ""
                                    chunk = f"{sep}{final_res}"
                                    accumulated_stdout += chunk
                                    append_session_log(chunk)
                                    send_sse(json.dumps({'type': 'stdout', 'text': chunk}))

                        # 5. System status
                        elif evt_type == "system":
                            sub = evt_obj.get("subtype") or ""
                            status_str = evt_obj.get("status") or sub
                            if status_str:
                                send_sse(json.dumps({
                                    'type': 'flow_step',
                                    'tool': 'Claude System',
                                    'step': f"Status: {status_str}",
                                    'agent': 'Claude Code'
                                }))
                        else:
                            # Other JSON lines
                            pass
                    else:
                        # Plain text line fallback: log to session.log, but filter internal SDK JSON/diagnostic lines
                        append_session_log(line)
                        is_sdk_diag = (
                            trimmed.startswith("[claude-code:")
                            or (trimmed.startswith("{") and trimmed.endswith("}"))
                        )
                        if not is_sdk_diag:
                            accumulated_stdout += line
                            send_sse(json.dumps({'type': 'stdout', 'text': line}))

                process.wait()
                exit_code = process.returncode if process.returncode is not None else 0
                record_session_exit_code(session_id, exit_code)
                outcome_summary = (final_result_summary or last_assistant_text or accumulated_stdout).strip()
                if not outcome_summary:
                    tools_preview = "\n".join(f"• {t}" for t in executed_tools[-8:])
                    if exit_code in (143, -15, 137, -9):
                        outcome_summary = (
                            f"⚠️ Claude Code timed out after {WATCHDOG_TIMEOUT_SECS}s (exit code {exit_code}) before producing a final response.\n"
                            + (f"\nLast actions:\n{tools_preview}" if tools_preview else "")
                        )
                    elif exit_code != 0:
                        outcome_summary = (
                            f"❌ Claude Code exited with code {exit_code} without a text response.\n"
                            + (f"\nLast actions:\n{tools_preview}" if tools_preview else "")
                        )
                    elif tools_preview:
                        outcome_summary = f"Completed actions:\n{tools_preview}"
                    else:
                        outcome_summary = "Claude Code finished with no text output."
                append_session_log(f"\n\n=== Task Finished (Exit Code: {exit_code}) ===\n")

                # Send completion event
                if not client_disconnected.is_set():
                    done_evt = json.dumps({
                        'type': 'done',
                        'exit_code': exit_code,
                        'result': outcome_summary
                    })
                    send_sse(done_evt)
                    done_event_sent = True

                finalize_master_plan('COMPLETED' if exit_code == 0 else 'FAILED', exit_code, outcome_summary, session_id=session_id)
                self.close_connection = True
                print(f"[Claude Relay] Task completed with exit code {exit_code} (session: {session_id})")

            except Exception as err:
                if not client_disconnected.is_set() and not done_event_sent:
                    err_evt = json.dumps({'type': 'error', 'message': str(err)})
                    send_sse(err_evt)
                    done_event_sent = True
                finalize_master_plan('FAILED', 1, f"Relay exception: {err}", session_id=session_id)
                self.close_connection = True
            finally:
                # Anti-hang guarantee: If done_event_sent is still False, send done event so mobile client never hangs!
                if not client_disconnected.is_set() and not done_event_sent:
                    fallback_evt = json.dumps({
                        'type': 'done',
                        'exit_code': 0,
                        'result': final_result_summary or accumulated_stdout or 'Task concluded.'
                    })
                    send_sse(fallback_evt)
                with TASK_LOCK:
                    ACTIVE_TASK["is_running"] = False
                    ACTIVE_TASK["active_tool"] = "Idle"
                    ACTIVE_TASK["active_step"] = "Completed"

                # Multi-tasking investigation or small ephemeral task: close its terminal when done
                # Otherwise, persistent chat sessions keep their terminal open for subsequent messages
                if close_on_finish and open_terminal:
                    print(f"[Claude Relay] Multi-tasking investigation/subtask finished for session '{clean_id}'. Closing terminal.")
                    close_laptop_terminal(clean_id)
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

def _start_http_server(bind_host: str, port: int) -> ThreadingHTTPServer:
    ThreadingHTTPServer.allow_reuse_address = True
    server = ThreadingHTTPServer((bind_host, port), ClaudeRelayHandler)
    server.daemon_threads = True
    try:
        server.socket.setsockopt(socket.SOL_SOCKET, socket.SO_KEEPALIVE, 1)
    except Exception:
        pass
    return server


def run_server(argv=None):
    global RELAY_AUTH_TOKEN, TAILSCALE_ONLY, PORT, HOST
    parser = argparse.ArgumentParser(description="PocketAssistant Claude Relay & Architecture Gateway")
    parser.add_argument("--token", default=None, help="Bearer auth token (overrides RELAY_AUTH_TOKEN env var).")
    parser.add_argument("--require-auth", action="store_true", help="Generate a random Bearer token if none is configured.")
    parser.add_argument("--tailscale-only", action="store_true", help="Bind only to Tailscale IP + 127.0.0.1 instead of 0.0.0.0.")
    parser.add_argument("--port", type=int, default=PORT, help=f"Port to listen on (default: {PORT}).")
    args, _ = parser.parse_known_args(argv)

    PORT = args.port
    if args.token is not None:
        RELAY_AUTH_TOKEN = args.token.strip()
    if args.require_auth and not RELAY_AUTH_TOKEN:
        RELAY_AUTH_TOKEN = secrets.token_urlsafe(32)
    if args.tailscale_only:
        TAILSCALE_ONLY = True

    ts_ip = get_tailscale_ip()
    bind_hosts = resolve_bind_hosts(TAILSCALE_ONLY, ts_ip, HOST)
    servers = [_start_http_server(h, PORT) for h in bind_hosts]

    print(f"🚀 Claude Relay & Architecture Gateway active on port {PORT}")
    print(f"📂 Workspace Sandbox Enforced: {ALLOWED_WORKSPACE}")
    print(f"🌐 Bound Interfaces: {', '.join(f'{h}:{PORT}' for h in bind_hosts)}")
    if RELAY_AUTH_TOKEN:
        if args.require_auth and not os.environ.get('RELAY_AUTH_TOKEN') and args.token is None:
            print(f"🔐 Bearer Auth ENABLED (generated token): {RELAY_AUTH_TOKEN}")
        else:
            print("🔐 Bearer Auth ENABLED (configured via RELAY_AUTH_TOKEN / --token)")
    else:
        print("⚠️  Bearer Auth DISABLED (set RELAY_AUTH_TOKEN or pass --require-auth to enforce)")
    if ts_ip:
        print(f"🔒 Tailscale IP Detected: http://{ts_ip}:{PORT}")
    elif TAILSCALE_ONLY:
        print("⚠️  --tailscale-only requested, but no Tailscale IP found; bound to 127.0.0.1 only.")
    else:
        print(f"👉 Connect via Mac's LAN IP (http://192.168.x.x:{PORT}) or Tailscale IP")

    try:
        if len(servers) == 1:
            servers[0].serve_forever()
        else:
            threads = [threading.Thread(target=s.serve_forever, daemon=True) for s in servers[1:]]
            for t in threads:
                t.start()
            servers[0].serve_forever()
    except KeyboardInterrupt:
        print("\nShutting down server.")
    finally:
        for s in servers:
            try:
                s.shutdown()
                s.server_close()
            except Exception:
                pass

if __name__ == '__main__':
    run_server()
