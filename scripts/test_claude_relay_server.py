#!/usr/bin/env python3
"""
Unit tests for claude_relay_server.py plan synchronization and source detection.
"""

import os
import sys
import tempfile
import unittest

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

if __name__ == '__main__':
    unittest.main()
