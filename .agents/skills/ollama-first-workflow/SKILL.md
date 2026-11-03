---
name: ollama-first-workflow
description: >-
  Inverted Dual-Brain workflow where local Ollama models do the bulk of the coding,
  and Gemini acts strictly as the Senior Code Reviewer and Quality Gatekeeper.
  Gemini critiques the local model's code, feeds the critique back to Ollama, and
  Ollama refines the code until Gemini approves.
---

# Ollama-First Development with Gemini Reviewer

In this workflow, **local Ollama models (`qwen2.5:7b` or `gemma4:31b`) write all initial code, implementations, and tests**. Gemini acts as the **Senior Reviewer / Quality Gatekeeper**, evaluating correctness, edge cases, type safety, and architectural standards, then passing critique back to the local model to implement fixes.

---

## 🔄 The Worker-Reviewer Refinement Loop

```
  ┌─────────────────────────────────────────────────────────────┐
  │ 1. TASK DELEGATION                                          │
  │ User requests a feature, bugfix, or component.              │
  └──────────────────────────────┬──────────────────────────────┘
                                 │
                                 ▼
  ┌─────────────────────────────────────────────────────────────┐
  │ 2. LOCAL OLLAMA IMPLEMENTATION (Primary Worker)             │
  │ • Ollama (qwen2.5:7b) writes the code draft locally.        │
  │ • Zero API cost, private, fast (~2-3s).                     │
  └──────────────────────────────┬──────────────────────────────┘
                                 │
                                 ▼
  ┌─────────────────────────────────────────────────────────────┐
  │ 3. GEMINI CODE REVIEW (Senior Reviewer & Gatekeeper)        │
  │ • Audits draft: logic, edge cases, typing, security, style. │
  │ • If issues found -> Produces specific, structured critique.│
  │ • If clean -> Approves (PASS) and applies to project.       │
  └──────────────────────────────┬──────────────────────────────┘
                                 │
                       Issues Found (Critique)
                                 │
                                 ▼
  ┌─────────────────────────────────────────────────────────────┐
  │ 4. LOCAL OLLAMA FIXES & REVISION                            │
  │ • Receives Gemini's feedback in conversation history.       │
  │ • Implements the requested corrections locally.             │
  │ • Passes revised draft back to Step 3 until approved.       │
  └─────────────────────────────────────────────────────────────┘
```

---

## 🛠️ Step-by-Step Procedure for Gemini

When a coding request is received:

### Step 1: Query Ollama for the Initial Implementation
Call `ollama_chat` via MCP with the task prompt:
```json
{
  "ServerName": "ollama",
  "ToolName": "ollama_chat",
  "Arguments": {
    "model": "qwen2.5:7b",
    "format": "markdown",
    "messages": [
      {
        "role": "system",
        "content": "You are a senior software developer. Write clean, production-ready code with comprehensive error handling and type annotations. Output only the code and essential comments."
      },
      {
        "role": "user",
        "content": "<User's task description and requirements>"
      }
    ],
    "options": "{\"temperature\": 0.2}"
  }
}
```

### Step 2: Gemini Reviews the Output
Gemini evaluates the code against:
1. **Functional Correctness**: Does it meet all user requirements?
2. **Edge Cases**: Nulls, negative numbers, boundary values, async timeouts, error catching.
3. **Type Safety & Contracts**: Accurate TypeScript/Python types, no loose `any`.
4. **Project Consistency**: Matches directory layout, naming conventions, and imports.

### Step 3: Pass Critique Back to Ollama for Revision
If any flaw or improvement opportunity is spotted, send a follow-up turn to `ollama_chat` preserving context:
```json
{
  "ServerName": "ollama",
  "ToolName": "ollama_chat",
  "Arguments": {
    "model": "qwen2.5:7b",
    "format": "markdown",
    "messages": [
      { "role": "system", "content": "..." },
      { "role": "user", "content": "<Original task>" },
      { "role": "assistant", "content": "<Ollama's draft>" },
      {
        "role": "user",
        "content": "GEMINI CODE REVIEW FEEDBACK:\n1. [Issue]: ...\n2. [Improvement]: ...\nPlease rewrite the complete, revised implementation addressing all points."
      }
    ],
    "options": "{\"temperature\": 0.1}"
  }
}
```

### Step 4: Verification and File Write
Once the revised code meets high standards:
1. Write or edit the file in the project workspace (`write_file` or `edit_file`).
2. Run project tests or linters (`run_command`).
3. Report the result transparently to the user, highlighting the local model's authorship and Gemini's review notes.

