# PocketAssistant Documentation

**Repository:** [https://github.com/ShaharZohar/PocketAssistant](https://github.com/ShaharZohar/PocketAssistant)

Welcome to the **PocketAssistant** documentation.

This repository combines a multi-agent local-first development environment on macOS with a Kotlin / Jetpack Compose Android client (`pocket-assistant/`) that connects securely over Tailscale to local Ollama models, Claude Code CLI, Neural TTS, and real-time web search.

---

## Documentation Index

| Document | Description |
| :--- | :--- |
| [ARCHITECTURE.md](./ARCHITECTURE.md) | Tri-Brain Actor-Critic workflow, Mobile-to-Mac Tailscale architecture, and MCP server layer |
| [SETUP_AND_SETTINGS.md](./SETUP_AND_SETTINGS.md) | Prerequisites, environment variables, Tailscale VPN setup, `.mcp.json`, LiteLLM config, and Android app settings |
| [RELAY_AND_SERVICES.md](./RELAY_AND_SERVICES.md) | HTTP/SSE API reference for `claude_relay_server.py`, Neural TTS (`tts_service.py`), Web Search (`web_search_engine.py`), and MCP servers |
| [ANDROID_APP.md](./ANDROID_APP.md) | Features, UI screens, voice pipeline, data layer, and foreground task monitoring in `pocket-assistant/` |
| [TESTING.md](./TESTING.md) | Running Python and Android unit test suites, test inventory, and mocking conventions |
