#!/usr/bin/env python3
"""
review_loop.py - Worker-Reviewer Refinement Engine
Runs local Ollama models as primary code authors, stages drafts for Gemini review,
and feeds Gemini feedback back to Ollama to fix issues and refine code.
"""

import os
import sys
import json
import argparse
import urllib.request
import urllib.error

OLLAMA_URL = "http://localhost:11434/api/chat"
STAGING_FILE = "REVIEW_STAGING.md"

def call_ollama(messages: list, model: str = "qwen2.5:7b", temperature: float = 0.2) -> str:
    """Send conversation messages to local Ollama model."""
    payload = {
        "model": model,
        "messages": messages,
        "stream": False,
        "options": {"temperature": temperature}
    }
    
    req = urllib.request.Request(
        OLLAMA_URL,
        data=json.dumps(payload).encode("utf-8"),
        headers={"Content-Type": "application/json", "Host": "localhost:11434"}
    )
    
    try:
        with urllib.request.urlopen(req, timeout=180) as resp:
            data = json.loads(resp.read().decode("utf-8"))
            return data.get("message", {}).get("content", "").strip()
    except urllib.error.HTTPError as e:
        error_body = e.read().decode("utf-8") if e.fp else ""
        sys.exit(f"Ollama HTTP Error {e.code}: {e.reason} - {error_body}")
    except urllib.error.URLError as e:
        sys.exit(f"Failed to connect to Ollama at {OLLAMA_URL}: {e}\nIs Ollama running ('ollama serve')?")

def update_staging_file(status: str, task: str, model: str, iteration: int, draft: str, feedback: str = "", target_file: str = ""):
    """Write state to REVIEW_STAGING.md."""
    content = f"""# Review Staging & Multi-Agent Handoff (REVIEW_STAGING.md)

This file acts as the asynchronous communication bridge between your **Local Ollama Model (Coder)** and **Gemini in Antigravity (Reviewer)**.

---

## Current Status: [{status}]
**Status:** `{status}`  
**Target File:** `{target_file}`  
**Acting Model:** `{model}`  
**Iteration:** {iteration}  

---

## 1. Task Requirements
{task}

---

## 2. Local Ollama Proposed Implementation (Iteration {iteration})

```
{draft}
```

---

## 3. Gemini Review Feedback
{feedback if feedback else "*Awaiting review from Gemini in Antigravity...*"}

---
"""
    with open(STAGING_FILE, "w", encoding="utf-8") as f:
        f.write(content)
    print(f"✓ Updated {STAGING_FILE} with status [{status}]")

def main():
    parser = argparse.ArgumentParser(description="Ollama-First with Gemini Review Loop")
    parser.add_argument("--task", "-t", required=True, help="Task description or coding requirements")
    parser.add_argument("--file", "-f", default="src/output_code", help="Target output file path")
    parser.add_argument("--model", "-m", default="qwen2.5:7b", help="Local Ollama model (default: qwen2.5:7b)")
    parser.add_argument("--feedback", help="Gemini feedback string to send back to Ollama for revision")
    
    args = parser.parse_args()
    
    system_prompt = (
        "You are an expert software developer. Write clean, modular, production-ready code. "
        "Include strict type annotations and handle edge cases gracefully."
    )
    
    if args.feedback:
        # Revision mode: Ollama receives review feedback and refines the code
        print(f"🔄 Feeding Gemini review back to local model ({args.model})...")
        messages = [
            {"role": "system", "content": system_prompt},
            {"role": "user", "content": args.task},
            {"role": "user", "content": f"GEMINI REVIEW CRITIQUE:\n{args.feedback}\n\nPlease revise the implementation to address all points."}
        ]
        revised = call_ollama(messages, model=args.model)
        update_staging_file(
            status="PENDING_REVIEW",
            task=args.task,
            model=args.model,
            iteration=2,
            draft=revised,
            feedback=f"Addressed prior review:\n{args.feedback}",
            target_file=args.file
        )
        print("\n=== REVISED CODE PRODUCED BY OLLAMA ===")
        print(revised)
    else:
        # Initial draft mode: Ollama writes first draft
        print(f"⚡ Requesting initial code draft from local model ({args.model})...")
        messages = [
            {"role": "system", "content": system_prompt},
            {"role": "user", "content": args.task}
        ]
        draft = call_ollama(messages, model=args.model)
        update_staging_file(
            status="PENDING_REVIEW",
            task=args.task,
            model=args.model,
            iteration=1,
            draft=draft,
            target_file=args.file
        )
        print("\n=== INITIAL DRAFT PRODUCED BY OLLAMA ===")
        print(draft)
        print(f"\n👉 Draft staged in '{STAGING_FILE}'. In Antigravity, ask Gemini: 'Review the staged code in REVIEW_STAGING.md'")

if __name__ == "__main__":
    main()

