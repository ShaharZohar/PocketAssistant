#!/usr/bin/env python3
"""
Lightweight delegation helper to run focused subtasks against local Ollama models.
Can be called from terminal, Claude Code, or Antigravity scripts without external python dependencies.
"""

import sys
import json
import argparse
import urllib.request
import urllib.error

OLLAMA_API_URL = "http://localhost:11434/api/chat"

SYSTEM_PROMPTS = {
    "default": "You are an expert, concise coding specialist. Output only production-ready code with minimal explanation.",
    "helper": "You are a concise algorithmic assistant. Write clean, type-annotated utility functions handling edge cases.",
    "test": "You are a senior QA engineer. Generate comprehensive unit tests (covering happy path, error handling, boundaries) with standard test frameworks (Jest/Vitest/Pytest).",
    "regex": "You are a regex specialist. Output the regular expression, explanation of groups, and validation code.",
    "review": "You are a strict code reviewer. Analyze the code for logic bugs, race conditions, memory leaks, and performance bottlenecks."
}

def query_ollama(model: str, prompt: str, task_type: str = "default", temperature: float = 0.1) -> str:
    system_msg = SYSTEM_PROMPTS.get(task_type, SYSTEM_PROMPTS["default"])
    
    payload = {
        "model": model,
        "messages": [
            {"role": "system", "content": system_msg},
            {"role": "user", "content": prompt}
        ],
        "stream": False,
        "options": {
            "temperature": temperature
        }
    }
    
    req = urllib.request.Request(
        OLLAMA_API_URL,
        data=json.dumps(payload).encode("utf-8"),
        headers={"Content-Type": "application/json", "Host": "localhost:11434"}
    )
    
    try:
        with urllib.request.urlopen(req, timeout=120) as resp:
            data = json.loads(resp.read().decode("utf-8"))
            return data.get("message", {}).get("content", "").strip()
    except urllib.error.HTTPError as e:
        error_body = e.read().decode("utf-8") if e.fp else ""
        return f"HTTP Error {e.code}: {e.reason} - {error_body}"
    except urllib.error.URLError as e:
        return f"Error connecting to Ollama at {OLLAMA_API_URL}: {e}"

def main():
    parser = argparse.ArgumentParser(description="Delegate coding subtasks to local Ollama models.")
    parser.add_argument("--model", "-m", default="qwen2.5:7b", help="Ollama model (e.g. qwen2.5:7b, gemma4:31b)")
    parser.add_argument("--type", "-t", choices=list(SYSTEM_PROMPTS.keys()), default="default", help="Task category")
    parser.add_argument("--prompt", "-p", required=True, help="Prompt or task instructions")
    parser.add_argument("--temp", type=float, default=0.1, help="Temperature (default: 0.1)")
    
    args = parser.parse_args()
    
    result = query_ollama(model=args.model, prompt=args.prompt, task_type=args.type, temperature=args.temp)
    print(result)

if __name__ == "__main__":
    main()
