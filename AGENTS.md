# Multi-Agent Coordination Protocol (AGENTS.md)

This project operates on an **Ollama-First, Gemini-Reviewed Actor-Critic Model**:

```
[Local Ollama / Claude Code] (Primary Author)
         │  (Initial Draft / Fixes)
         ▼
[Gemini in Antigravity] (Senior Reviewer & Gatekeeper)
         │  (Actionable Critique & Edge-Cases)
         ▼
[Local Ollama / Claude Code] (Applies Refinement)
```

---

## 🤝 Rules of Engagement

1. **Authorship**:
   - The bulk of coding, unit test generation, and utility authoring is performed locally by **Ollama (`qwen2.5:7b` / `gemma4:31b`)** or **Claude Code running on local Ollama**.
   - Zero unnecessary API spend: local models run private and fast.

2. **Code Review & Quality Control**:
   - **Gemini (Antigravity)** acts as the Senior Reviewer.
   - Every major implementation is reviewed for logic correctness, boundary/edge conditions, type safety, and security.
   - Gemini does not rewrite code from scratch if local models can fix it; Gemini returns specific, structured review items for the local model to address.

3. **Staging & Communication**:
   - Asynchronous handoffs are recorded in `REVIEW_STAGING.md`.
   - Local model posts draft -> Gemini posts review notes -> Local model posts revised code -> Gemini marks `APPROVED`.
