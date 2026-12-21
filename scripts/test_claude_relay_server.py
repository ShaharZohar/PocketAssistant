#!/usr/bin/env python3
"""
Unit tests for claude_relay_server.py plan synchronization and source detection.
"""

import os
import sys
import json
import tempfile
import unittest
from unittest.mock import patch, MagicMock

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import claude_relay_server

class TestClaudeRelayServer(unittest.TestCase):

    def setUp(self):
        self.test_dir = tempfile.TemporaryDirectory()
        self.orig_plan_file = claude_relay_server.MASTER_PLAN_FILE
        self.orig_tasks_file = claude_relay_server.TASKS_FILE

        claude_relay_server.MASTER_PLAN_FILE = os.path.join(self.test_dir.name, "MASTER_PLAN.md")
        claude_relay_server.TASKS_FILE = os.path.join(self.test_dir.name, "TASKS.md")

    def tearDown(self):
        claude_relay_server.MASTER_PLAN_FILE = self.orig_plan_file
        claude_relay_server.TASKS_FILE = self.orig_tasks_file
        self.test_dir.cleanup()

    def test_init_master_plan(self):
        prompt = "Build comprehensive unit tests"
        claude_relay_server.init_master_plan(prompt, self.test_dir.name)

        self.assertTrue(os.path.exists(claude_relay_server.MASTER_PLAN_FILE))
        self.assertTrue(os.path.exists(claude_relay_server.TASKS_FILE))

        with open(claude_relay_server.MASTER_PLAN_FILE, "r", encoding="utf-8") as f:
            plan_content = f.read()

        self.assertIn("Master Execution Plan", plan_content)
        self.assertIn(prompt, plan_content)
        self.assertIn("IN_PROGRESS", plan_content)
        self.assertIn("Real-Time Tool & Step Ledger", plan_content)

        with open(claude_relay_server.TASKS_FILE, "r", encoding="utf-8") as f:
            tasks_content = f.read()

        self.assertIn("Task Started", tasks_content)
        self.assertIn(prompt, tasks_content)
        self.assertIn("IN_PROGRESS", tasks_content)

    def test_record_plan_step(self):
        claude_relay_server.init_master_plan("Test plan step", self.test_dir.name)
        claude_relay_server.record_plan_step("Bash", "git status", "Check git status")
        claude_relay_server.record_plan_step("File Reader", "MainActivity.kt", "Inspect main activity")

        with open(claude_relay_server.MASTER_PLAN_FILE, "r", encoding="utf-8") as f:
            plan_content = f.read()

        self.assertIn("Bash", plan_content)
        self.assertIn("Check git status", plan_content)
        self.assertIn("File Reader", plan_content)
        self.assertIn("Inspect main activity", plan_content)

        with open(claude_relay_server.TASKS_FILE, "r", encoding="utf-8") as f:
            tasks_content = f.read()

        self.assertIn("Bash: git status", tasks_content)
        self.assertIn("File Reader: MainActivity.kt", tasks_content)

    def test_finalize_master_plan_success(self):
        claude_relay_server.init_master_plan("Finalize test", self.test_dir.name)
        claude_relay_server.record_plan_step("Compiler", "Gradle build", "Build debug APK")
        claude_relay_server.finalize_master_plan("COMPLETED", 0, "Build and tests succeeded 100%.")

        with open(claude_relay_server.MASTER_PLAN_FILE, "r", encoding="utf-8") as f:
            plan_content = f.read()

        self.assertIn("COMPLETED", plan_content)
        self.assertIn("Build and tests succeeded 100%.", plan_content)
        self.assertNotIn("`IN_PROGRESS` ⚡", plan_content)

        with open(claude_relay_server.TASKS_FILE, "r", encoding="utf-8") as f:
            tasks_content = f.read()

        self.assertIn("COMPLETED", tasks_content)
        self.assertIn("exit code 0", tasks_content)

    def test_is_asking_for_source(self):
        # English
        self.assertTrue(claude_relay_server.is_asking_for_source("Where did you find this?"))
        self.assertTrue(claude_relay_server.is_asking_for_source("what is the source?"))
        self.assertTrue(claude_relay_server.is_asking_for_source("show me the link"))
        self.assertFalse(claude_relay_server.is_asking_for_source("How do I write a Kotlin function?"))

        # Hebrew
        self.assertTrue(claude_relay_server.is_asking_for_source("איפה מצאת את זה?"))
        self.assertTrue(claude_relay_server.is_asking_for_source("מאיזה אתר זה?"))
        self.assertTrue(claude_relay_server.is_asking_for_source("תן לי קישור"))
        self.assertFalse(claude_relay_server.is_asking_for_source("מה השעה עכשיו?"))

    def test_get_claude_controller_options(self):
        options = claude_relay_server.get_claude_controller_options()
        self.assertEqual(options["status"], "ok")
        self.assertIn("models", options)
        self.assertIn("permission_modes", options)
        self.assertIn("thinking_presets", options)
        self.assertIn("role_presets", options)
        self.assertIn("quick_actions", options)
        self.assertIn("workspaces", options)

        model_ids = [m["short_id"] for m in options["models"]]
        self.assertIn("claude-3-7-sonnet", model_ids)
        self.assertIn("claude-3-5-sonnet", model_ids)
        self.assertIn("qwen2.5:7b", model_ids)

        perm_ids = [p["id"] for p in options["permission_modes"]]
        self.assertIn("bypassPermissions", perm_ids)
        self.assertIn("acceptNonDestructive", perm_ids)
        self.assertIn("planOnly", perm_ids)

    def test_build_claude_command_default(self):
        cmd = claude_relay_server.build_claude_command("Run tests")
        self.assertIn("-p", cmd)
        self.assertIn("Run tests", cmd)
        self.assertIn("--permission-mode", cmd)
        self.assertIn("bypassPermissions", cmd)
        self.assertIn("--dangerously-skip-permissions", cmd)
        self.assertIn("--output-format", cmd)
        self.assertIn("stream-json", cmd)
        self.assertIn("--append-system-prompt", cmd)

    def test_build_claude_command_full_options(self):
        data = {
            "model": "claude-3-7-sonnet",
            "permission_mode": "planOnly",
            "dangerously_skip_permissions": False,
            "max_thinking_tokens": 8000,
            "continue_session": True,
            "resume_session_id": "sess_12345",
            "append_system_prompt": "Focus on Kotlin Compose tests."
        }
        cmd = claude_relay_server.build_claude_command("Analyze architecture", data=data)
        self.assertIn("-p", cmd)
        self.assertIn("Analyze architecture", cmd)
        self.assertIn("--model", cmd)
        self.assertIn(claude_relay_server.DEFAULT_LOCAL_OLLAMA_MODEL, cmd)
        self.assertIn("--permission-mode", cmd)
        self.assertIn("planOnly", cmd)
        self.assertNotIn("--dangerously-skip-permissions", cmd)
        self.assertIn("--max-thinking-tokens", cmd)
        self.assertIn("8000", cmd)
        self.assertIn("-c", cmd)
        self.assertIn("--resume", cmd)
        self.assertIn("sess_12345", cmd)

        # Ensure append system prompt is embedded in system prompt rule
        sys_prompt_idx = cmd.index("--append-system-prompt") + 1
        self.assertIn("Focus on Kotlin Compose tests.", cmd[sys_prompt_idx])
        self.assertIn("hybrid-workspace", cmd[sys_prompt_idx])

    def test_build_claude_command_clean_cli_no_add_dir(self):
        cmd = claude_relay_server.build_claude_command("Create an isolated calculator tool")
        self.assertNotIn("--add-dir", cmd)
        sys_prompt_idx = cmd.index("--append-system-prompt") + 1
        sys_prompt = cmd[sys_prompt_idx]
        self.assertIn("standard CLI Claude Code tool", sys_prompt)
        self.assertIn("scratch", sys_prompt)
        self.assertIn("Do NOT review git status", sys_prompt)

    def test_session_scratch_isolation_and_cleanup(self):
        orig_sessions_dir = claude_relay_server.SESSIONS_SCRATCH_DIR
        test_sessions_dir = os.path.join(self.test_dir.name, "sessions")
        claude_relay_server.SESSIONS_SCRATCH_DIR = test_sessions_dir
        claude_relay_server.MASTER_PLAN_FILE = None
        claude_relay_server.TASKS_FILE = None

        test_sess_id = "test_sess_abc123"
        prompt = "Build isolated module from scratch"

        claude_relay_server.init_master_plan(prompt, self.test_dir.name, session_id=test_sess_id)
        session_plan = claude_relay_server.get_session_plan_file(test_sess_id)
        session_tasks = claude_relay_server.get_session_tasks_file(test_sess_id)

        self.assertTrue(os.path.exists(session_plan))
        self.assertTrue(os.path.exists(session_tasks))

        with open(session_plan, "r", encoding="utf-8") as f:
            plan_text = f.read()
        self.assertIn(test_sess_id, plan_text)
        self.assertIn(prompt, plan_text)

        claude_relay_server.record_plan_step("Compiler", "Compile module", "Clean build", session_id=test_sess_id)
        claude_relay_server.finalize_master_plan("COMPLETED", 0, "Build OK", session_id=test_sess_id)

        with open(session_plan, "r", encoding="utf-8") as f:
            self.assertIn("COMPLETED", f.read())

        # Cleanup session
        claude_relay_server.cleanup_session(test_sess_id)
        self.assertFalse(os.path.exists(claude_relay_server.get_session_dir(test_sess_id, create=False)))

        claude_relay_server.SESSIONS_SCRATCH_DIR = orig_sessions_dir

    def test_terminal_session_reuse_and_logging(self):
        orig_sessions_dir = claude_relay_server.SESSIONS_SCRATCH_DIR
        test_sessions_dir = os.path.join(self.test_dir.name, "sessions")
        claude_relay_server.SESSIONS_SCRATCH_DIR = test_sessions_dir

        sess_id = "test_reuse_sess_456"
        log_file = claude_relay_server.get_session_log_file(sess_id)

        # Mark session as having an active terminal viewer
        with claude_relay_server.TERMINAL_LOCK:
            claude_relay_server.ACTIVE_TERMINAL_SESSIONS.add(sess_id)

        # Call open_laptop_terminal for message 1
        claude_relay_server.open_laptop_terminal(sess_id, "Message 1: analyze repo", self.test_dir.name)
        self.assertTrue(os.path.exists(log_file))
        with open(log_file, "r", encoding="utf-8") as f:
            content1 = f.read()
        self.assertIn("Message 1: analyze repo", content1)

        # Call open_laptop_terminal for message 2 in the same session (should reuse window and append banner)
        claude_relay_server.open_laptop_terminal(sess_id, "Message 2: run tests", self.test_dir.name)
        with open(log_file, "r", encoding="utf-8") as f:
            content2 = f.read()
        self.assertIn("Message 1: analyze repo", content2)
        self.assertIn("Message 2: run tests", content2)
        self.assertIn("⚡ [New Message]: Message 2: run tests", content2)

        # Verify close_laptop_terminal discards session from active set
        claude_relay_server.close_laptop_terminal(sess_id)
        with claude_relay_server.TERMINAL_LOCK:
            self.assertNotIn(sess_id, claude_relay_server.ACTIVE_TERMINAL_SESSIONS)

        claude_relay_server.SESSIONS_SCRATCH_DIR = orig_sessions_dir

    def test_tts_voices_endpoint(self):
        handler = claude_relay_server.ClaudeRelayHandler.__new__(claude_relay_server.ClaudeRelayHandler)
        with tempfile.SpooledTemporaryFile() as wfile:
            handler.wfile = wfile
            handler.headers = {}
            handler._headers_buffer = []
            handler.send_response = MagicMock()
            handler.send_header = MagicMock()
            handler.end_headers = MagicMock()
            handler._send_cors_headers = MagicMock()

            handler.handle_tts_voices()

            handler.send_response.assert_called_with(200)
            handler.send_header.assert_any_call('Content-Type', 'application/json')
            wfile.seek(0)
            res_data = json.loads(wfile.read().decode('utf-8'))
            self.assertEqual(res_data["default_male_hebrew"], "he-IL-AvriNeural")
            self.assertEqual(res_data["default_male_english"], "en-US-GuyNeural")
            self.assertTrue(any(v["id"] == "he-IL-AvriNeural" for v in res_data["voices"]))
            self.assertTrue(any(v["id"] == "en-US-GuyNeural" for v in res_data["voices"]))

    @patch("tts_service.synthesize_speech")
    def test_tts_get_endpoint(self, mock_synth):
        mock_synth.return_value = b"FAKE_AUDIO_BYTES_GET"

        handler = claude_relay_server.ClaudeRelayHandler.__new__(claude_relay_server.ClaudeRelayHandler)
        handler.path = "/api/tts?text=Hello&voice=en-US-GuyNeural"
        with tempfile.SpooledTemporaryFile() as wfile:
            handler.wfile = wfile
            handler.headers = {}
            handler._headers_buffer = []
            handler.send_response = MagicMock()
            handler.send_header = MagicMock()
            handler.end_headers = MagicMock()
            handler._send_cors_headers = MagicMock()

            handler.handle_tts_get()

            mock_synth.assert_called_once_with("Hello", voice="en-US-GuyNeural", rate="+0%", pitch="+0Hz")
            handler.send_response.assert_called_with(200)
            handler.send_header.assert_any_call('Content-Type', 'audio/mpeg')
            wfile.seek(0)
            self.assertEqual(wfile.read(), b"FAKE_AUDIO_BYTES_GET")

    @patch("tts_service.synthesize_speech")
    def test_tts_post_endpoint(self, mock_synth):
        mock_synth.return_value = b"FAKE_AUDIO_BYTES_POST"

        payload = json.dumps({"text": "שלום עולם", "voice": "he-IL-AvriNeural"}).encode('utf-8')
        with tempfile.SpooledTemporaryFile() as rfile, tempfile.SpooledTemporaryFile() as wfile:
            rfile.write(payload)
            rfile.seek(0)

            handler = claude_relay_server.ClaudeRelayHandler.__new__(claude_relay_server.ClaudeRelayHandler)
            handler.path = "/api/tts"
            handler.headers = {'Content-Length': str(len(payload))}
            handler.rfile = rfile
            handler.wfile = wfile
            handler._headers_buffer = []
            handler.send_response = MagicMock()
            handler.send_header = MagicMock()
            handler.end_headers = MagicMock()
            handler._send_cors_headers = MagicMock()

            handler.handle_tts_post()

            mock_synth.assert_called_once_with("שלום עולם", voice="he-IL-AvriNeural", rate="+0%", pitch="+0Hz")
            handler.send_response.assert_called_with(200)
            handler.send_header.assert_any_call('Content-Type', 'audio/mpeg')
            wfile.seek(0)
            self.assertEqual(wfile.read(), b"FAKE_AUDIO_BYTES_POST")

    def test_approval_lifecycle_and_endpoints(self):
        with claude_relay_server.APPROVAL_LOCK:
            claude_relay_server.PENDING_APPROVALS.clear()

        def make_handler(method_path, body_bytes=b""):
            rfile = tempfile.SpooledTemporaryFile()
            wfile = tempfile.SpooledTemporaryFile()
            if body_bytes:
                rfile.write(body_bytes)
                rfile.seek(0)
            h = claude_relay_server.ClaudeRelayHandler.__new__(claude_relay_server.ClaudeRelayHandler)
            h.path = method_path
            h.headers = {'Content-Length': str(len(body_bytes))}
            h.rfile = rfile
            h.wfile = wfile
            h._headers_buffer = []
            h.send_response = MagicMock()
            h.send_header = MagicMock()
            h.end_headers = MagicMock()
            h._send_cors_headers = MagicMock()
            return h, rfile, wfile

        # 1. POST /api/approvals/request
        req_payload = json.dumps({"action": "Deploy release", "details": "v1.2.3", "session_id": "s1"}).encode("utf-8")
        h, rfile, wfile = make_handler("/api/approvals/request", req_payload)
        h.do_POST()
        rfile.close()
        wfile.seek(0)
        created = json.loads(wfile.read().decode("utf-8"))
        wfile.close()
        req_id = created["request_id"]
        self.assertEqual(created["status"], "pending")
        self.assertEqual(created["action"], "Deploy release")

        # 2. GET /api/approvals/pending
        h, rfile, wfile = make_handler("/api/approvals/pending")
        h.do_GET()
        rfile.close()
        wfile.seek(0)
        pending_resp = json.loads(wfile.read().decode("utf-8"))
        wfile.close()
        self.assertEqual(len(pending_resp["pending"]), 1)
        self.assertEqual(pending_resp["pending"][0]["request_id"], req_id)

        # 3. POST /api/approvals/respond/<id> (approve)
        resp_payload = json.dumps({"approved": True}).encode("utf-8")
        h, rfile, wfile = make_handler(f"/api/approvals/respond/{req_id}", resp_payload)
        h.do_POST()
        rfile.close()
        wfile.seek(0)
        resp_data = json.loads(wfile.read().decode("utf-8"))
        wfile.close()
        self.assertEqual(resp_data["status"], "approved")

        # 4. GET /api/approvals/status/<id>
        h, rfile, wfile = make_handler(f"/api/approvals/status/{req_id}")
        h.do_GET()
        rfile.close()
        wfile.seek(0)
        status_data = json.loads(wfile.read().decode("utf-8"))
        wfile.close()
        self.assertEqual(status_data["status"], "approved")

        # 5. GET /api/approvals/pending should now be empty
        h, rfile, wfile = make_handler("/api/approvals/pending")
        h.do_GET()
        rfile.close()
        wfile.seek(0)
        pending_after = json.loads(wfile.read().decode("utf-8"))
        wfile.close()
        self.assertEqual(pending_after["pending"], [])

    def test_bearer_auth_helpers_and_bind_hosts(self):
        self.assertEqual(claude_relay_server.extract_bearer_token("Bearer SecretToken123"), "SecretToken123")
        self.assertEqual(claude_relay_server.extract_bearer_token("bearer   MyToken  "), "MyToken")
        self.assertIsNone(claude_relay_server.extract_bearer_token("Basic abc"))
        self.assertIsNone(claude_relay_server.extract_bearer_token("Bearer   "))
        self.assertIsNone(claude_relay_server.extract_bearer_token(None))

        self.assertTrue(claude_relay_server.is_authorized(None, ""))
        self.assertTrue(claude_relay_server.is_authorized("Bearer SecretToken123", "SecretToken123"))
        self.assertFalse(claude_relay_server.is_authorized("Bearer secrettoken123", "SecretToken123"))
        self.assertFalse(claude_relay_server.is_authorized(None, "SecretToken123"))

        self.assertEqual(
            claude_relay_server.resolve_bind_hosts(True, "100.99.93.43"),
            ["127.0.0.1", "100.99.93.43"],
        )
        self.assertEqual(
            claude_relay_server.resolve_bind_hosts(True, None),
            ["127.0.0.1"],
        )
        self.assertEqual(
            claude_relay_server.resolve_bind_hosts(False, "100.99.93.43"),
            ["0.0.0.0"],
        )

    def test_handler_enforces_bearer_token_except_health(self):
        import io
        orig_token = claude_relay_server.RELAY_AUTH_TOKEN
        claude_relay_server.RELAY_AUTH_TOKEN = "TopSecret-Token"
        try:
            def make_handler(path, headers=None):
                h = claude_relay_server.ClaudeRelayHandler.__new__(claude_relay_server.ClaudeRelayHandler)
                h.path = path
                h.headers = headers or {}
                h.client_address = ("192.168.1.50", 54321)
                h.rfile = io.BytesIO(b"")
                wfile = io.BytesIO()
                h.wfile = wfile
                h.send_response = MagicMock()
                h.send_header = MagicMock()
                h.end_headers = MagicMock()
                h._send_cors_headers = MagicMock()
                return h, wfile

            # /health remains accessible without auth and reports auth_required=True
            h, wfile = make_handler("/health")
            h.do_GET()
            h.send_response.assert_called_with(200)
            wfile.seek(0)
            health = json.loads(wfile.read().decode("utf-8"))
            self.assertTrue(health["auth_required"])

            # /api/processes without token -> 401
            h, wfile = make_handler("/api/processes")
            h.do_GET()
            h.send_response.assert_called_with(401)

            # /api/processes with wrong token -> 401
            h, wfile = make_handler("/api/processes", {"Authorization": "Bearer wrong"})
            h.do_GET()
            h.send_response.assert_called_with(401)

            # /api/processes with valid token -> 200
            h, wfile = make_handler("/api/processes", {"Authorization": "Bearer TopSecret-Token"})
            h.do_GET()
            h.send_response.assert_called_with(200)

            # POST /api/approvals/request without token -> 401
            h, wfile = make_handler("/api/approvals/request")
            h.do_POST()
            h.send_response.assert_called_with(401)
        finally:
            claude_relay_server.RELAY_AUTH_TOKEN = orig_token

    def test_build_claude_command_maps_local_ollama_models(self):
        cmd_gemma = claude_relay_server.build_claude_command("hello", {"model": "gemma4:31b"})
        self.assertIn("gemma4:31b", cmd_gemma)
        self.assertIn("--max-turns", cmd_gemma)

        cmd_legacy = claude_relay_server.build_claude_command("hello", {"model": "claude-3-7-sonnet-20250219"})
        self.assertIn(claude_relay_server.DEFAULT_LOCAL_OLLAMA_MODEL, cmd_legacy)
        self.assertNotIn("claude-3-7-sonnet-20250219", cmd_legacy)

    def test_resolve_max_turns_and_clamping(self):
        self.assertEqual(
            claude_relay_server.resolve_max_turns(base_env={}),
            claude_relay_server.DEFAULT_CLAUDE_MAX_TURNS,
        )
        self.assertEqual(
            claude_relay_server.resolve_max_turns(base_env={"CLAUDE_CODE_MAX_TURNS": "16"}),
            16,
        )
        self.assertEqual(
            claude_relay_server.resolve_max_turns(
                data={"max_turns": 6},
                base_env={"CLAUDE_CODE_MAX_TURNS": "16"},
            ),
            6,
        )
        self.assertEqual(
            claude_relay_server.resolve_max_turns(data={"max_turns": 999}, base_env={}),
            claude_relay_server.MAX_CLAUDE_MAX_TURNS,
        )
        for bad in (None, "", "abc", 0, -5, True, False, 2.5):
            self.assertEqual(
                claude_relay_server.resolve_max_turns(data={"max_turns": bad}, base_env={}),
                claude_relay_server.DEFAULT_CLAUDE_MAX_TURNS,
            )

    def test_should_continue_session_skips_after_timeout(self):
        sid = "test_timeout_guard_session"
        try:
            claude_relay_server.clear_session_exit_code(sid)
            self.assertFalse(claude_relay_server.should_continue_session(sid, False))
            self.assertTrue(claude_relay_server.should_continue_session(sid, True))

            claude_relay_server.record_session_exit_code(sid, 0)
            self.assertTrue(claude_relay_server.should_continue_session(sid, True))

            for code in (143, -15, 137, -9):
                claude_relay_server.record_session_exit_code(sid, code)
                self.assertFalse(
                    claude_relay_server.should_continue_session(sid, True),
                    f"Expected continue=False after exit code {code}",
                )

            claude_relay_server.clear_session_exit_code(sid)
            self.assertTrue(claude_relay_server.should_continue_session(sid, True))
        finally:
            claude_relay_server.clear_session_exit_code(sid)

    def test_resolve_effort_level_and_command_flag(self):
        self.assertEqual(
            claude_relay_server.resolve_effort_level(base_env={}),
            claude_relay_server.DEFAULT_CLAUDE_EFFORT,
        )
        self.assertEqual(
            claude_relay_server.resolve_effort_level(base_env={"CLAUDE_CODE_EFFORT": " Medium "}),
            "medium",
        )
        self.assertEqual(
            claude_relay_server.resolve_effort_level(
                data={"effort": "HIGH"},
                base_env={"CLAUDE_CODE_EFFORT": "low"},
            ),
            "high",
        )
        for bad in (None, "", "ultra", 123, True):
            self.assertEqual(
                claude_relay_server.resolve_effort_level(
                    data={"effort": bad},
                    base_env={"CLAUDE_CODE_EFFORT": "medium"},
                ),
                "medium",
            )
            self.assertEqual(
                claude_relay_server.resolve_effort_level(
                    data={"effort": bad},
                    base_env={"CLAUDE_CODE_EFFORT": "invalid"},
                ),
                claude_relay_server.DEFAULT_CLAUDE_EFFORT,
            )

        cmd = claude_relay_server.build_claude_command("hello", {"model": "gemma4:31b"})
        self.assertIn("--effort", cmd)
        self.assertEqual(cmd[cmd.index("--effort") + 1], "low")
        sys_prompt = cmd[cmd.index("--append-system-prompt") + 1]
        self.assertIn("ls -R", sys_prompt)

    def test_should_watchdog_terminate_inactivity_and_ceiling(self):
        # Active task past idle_timeout from start_ts, but recent activity -> should NOT terminate
        self.assertEqual(
            claude_relay_server.should_watchdog_terminate(
                now=700.0, start_ts=0.0, last_activity_ts=650.0, idle_timeout_secs=600, max_total_secs=1800
            ),
            (False, ""),
        )
        # Idle task past idle_timeout -> terminate with "idle"
        self.assertEqual(
            claude_relay_server.should_watchdog_terminate(
                now=700.0, start_ts=0.0, last_activity_ts=50.0, idle_timeout_secs=600, max_total_secs=1800
            ),
            (True, "idle"),
        )
        # Active task past absolute max_total_secs -> terminate with "max_total"
        self.assertEqual(
            claude_relay_server.should_watchdog_terminate(
                now=1850.0, start_ts=0.0, last_activity_ts=1840.0, idle_timeout_secs=600, max_total_secs=1800
            ),
            (True, "max_total"),
        )

    def test_build_claude_env_default_and_inheritance(self):
        env = claude_relay_server.build_claude_env(base_env={})
        self.assertEqual(env["ANTHROPIC_BASE_URL"], "http://127.0.0.1:11434")
        self.assertEqual(env["ANTHROPIC_AUTH_TOKEN"], "ollama")
        self.assertEqual(env["ANTHROPIC_API_KEY"], "")
        self.assertEqual(
            env["CLAUDE_CODE_MAX_OUTPUT_TOKENS"],
            str(claude_relay_server.DEFAULT_CLAUDE_MAX_OUTPUT_TOKENS),
        )

        inherited = claude_relay_server.build_claude_env(
            base_env={"CLAUDE_CODE_MAX_OUTPUT_TOKENS": " 40960 "}
        )
        self.assertEqual(inherited["CLAUDE_CODE_MAX_OUTPUT_TOKENS"], "40960")

    def test_build_claude_env_request_override_and_clamping(self):
        overridden = claude_relay_server.build_claude_env(
            data={"max_output_tokens": 16384},
            base_env={"CLAUDE_CODE_MAX_OUTPUT_TOKENS": "40960"},
        )
        self.assertEqual(overridden["CLAUDE_CODE_MAX_OUTPUT_TOKENS"], "16384")

        str_override = claude_relay_server.build_claude_env(
            data={"max_output_tokens": "24576"},
            base_env={},
        )
        self.assertEqual(str_override["CLAUDE_CODE_MAX_OUTPUT_TOKENS"], "24576")

        too_low = claude_relay_server.build_claude_env(
            data={"max_output_tokens": 256},
            base_env={},
        )
        self.assertEqual(
            too_low["CLAUDE_CODE_MAX_OUTPUT_TOKENS"],
            str(claude_relay_server.MIN_CLAUDE_MAX_OUTPUT_TOKENS),
        )

        too_high = claude_relay_server.build_claude_env(
            data={"max_output_tokens": 999999},
            base_env={},
        )
        self.assertEqual(
            too_high["CLAUDE_CODE_MAX_OUTPUT_TOKENS"],
            str(claude_relay_server.MAX_CLAUDE_MAX_OUTPUT_TOKENS),
        )

    def test_build_claude_env_ignores_invalid_values(self):
        for bad_val in (None, "", "invalid", -1024, 0, True, False, 3.14):
            env = claude_relay_server.build_claude_env(
                data={"max_output_tokens": bad_val},
                base_env={"CLAUDE_CODE_MAX_OUTPUT_TOKENS": "40960"},
            )
            self.assertEqual(env["CLAUDE_CODE_MAX_OUTPUT_TOKENS"], "40960", f"Failed for {bad_val!r}")

            env_default = claude_relay_server.build_claude_env(
                data={"max_output_tokens": bad_val},
                base_env={"CLAUDE_CODE_MAX_OUTPUT_TOKENS": "not-a-number"},
            )
            self.assertEqual(
                env_default["CLAUDE_CODE_MAX_OUTPUT_TOKENS"],
                str(claude_relay_server.DEFAULT_CLAUDE_MAX_OUTPUT_TOKENS),
                f"Failed fallback for {bad_val!r}",
            )

if __name__ == '__main__':
    unittest.main()
