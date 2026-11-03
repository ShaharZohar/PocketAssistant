# Pocket AI Assistant (Android Kotlin)

An Android Voice & Text Personal Assistant written in **Kotlin (Jetpack Compose)** that connects to:
1. **Local Ollama Models** on your Mac (`qwen2.5:7b` / `gemma4:31b`) for fast conversational chat.
2. **Claude Code CLI** on your Mac for executing autonomous coding tasks and terminal loops from your phone.

---

## 🚀 Setup & Running Guide

### Step 1: Prepare Your Mac Host
1. **Enable Ollama LAN Access**:
   By default, Ollama binds to `127.0.0.1`. Allow your phone to reach Ollama over Wi-Fi:
   ```bash
   OLLAMA_HOST=0.0.0.0:11434 ollama serve
   ```
2. **Start the Claude Code Relay Daemon**:
   In your workspace root, start the lightweight bridge server:
   ```bash
   python3 scripts/claude_relay_server.py
   ```
   Note your Mac's LAN IP (e.g. `192.168.1.50` or Tailscale IP).

---

### Step 2: Open and Run the Android App
1. Open **Android Studio**.
2. Select **Open** and select the `mobile-assistant/` folder.
3. Sync Gradle and run the app on your physical Android device or emulator.
4. In the app:
   - Tap the ⚙️ **Settings** icon in the top bar.
   - Enter your Mac's LAN IP (e.g., `192.168.1.50`).

---

## 🎙️ How to Interact

### Conversational Mode (Ollama)
- Tap the microphone button or type a question:
  - *"What is a Kotlin StateFlow?"*
  - *"Summarize the current project architecture."*
- Ollama streams tokens instantly, and the app speaks the reply out loud as it arrives.

### Coding & Agentic Tasks (Claude Code)
- Switch the pill to **⚡ Claude Code**, or start your prompt with *"Claude, ..."*:
  - *"Claude, run the test suite and fix failing tests in auth"*
  - *"Claude, scaffold a user profile screen in Compose"*
- The app displays real-time streaming terminal logs directly on your phone!
