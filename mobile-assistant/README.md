# Zull Assistant (Pocket AI Assistant) (Android Kotlin) with Tailscale & Voice Refinements

**Zull Assistant (Pocket AI Assistant)** is an Android Voice & Text Personal Assistant written in **Kotlin (Jetpack Compose)** that connects securely anywhere in the world using **Tailscale** to:
1. **Local Ollama Models** on your Mac (`qwen2.5:7b` / `gemma4:31b`) for sub-second streaming conversational voice chat.
2. **Claude Code CLI** on your Mac for executing autonomous coding tasks and terminal loops from your phone.

---

## 🔒 1. Tailscale Setup (Connect from Anywhere on 4G/5G)

Tailscale creates an end-to-end encrypted WireGuard mesh between your Mac and your Android phone:

1. **Install Tailscale on your Mac**:
   - Download from [tailscale.com/download](https://tailscale.com/download) or `brew install tailscale`.
   - Sign in and note your Mac's Tailscale IP (starts with `100.x.y.z`).
2. **Install Tailscale on your Android Phone**:
   - Install **Tailscale** from Google Play Store.
   - Sign in to the same account and toggle VPN **ON**.
3. **Start Host Services on Mac**:
   ```bash
   # Bind Ollama to all interfaces (including Tailscale 100.x.y.z):
   OLLAMA_HOST=0.0.0.0:11434 ollama serve

   # Start the Claude Code Relay Daemon:
   python3 scripts/claude_relay_server.py
   ```
   The relay server will automatically detect and print your Tailscale address:
   `🔒 Tailscale IP Detected: http://100.x.y.z:8765`

4. **In the Android App**:
   - Tap ⚙️ **Settings** and enter your Mac's `100.x.y.z` IP.
   - You can now talk to your local models and Claude Code from home, office, or mobile data!

---

## 🎙️ 2. Refined Voice Features

### ⚡ 1. Low-Latency Streaming Speech
- As tokens stream from Ollama, words are accumulated into sentence chunks (`.`, `?`, `!`, `\n`).
- The Android `TextToSpeech` engine begins speaking the first sentence within **~300–400ms**, even while the model is still generating the rest of the response.

### 🛑 2. Barge-In (Instant Interruption)
- If the assistant is speaking and you want to stop it or ask a follow-up:
  - Simply start talking or tap the screen / mic.
  - The TTS audio instantly cuts off (`tts.stop()`), sentence queue clears, and speech recognition takes over immediately.

### 🔄 3. Continuous Hands-Free Mode (Turn-Taking)
- Toggle the 👂 **Hands-free icon** in the top bar.
- When enabled, as soon as the assistant finishes answering, the microphone automatically arms itself after a 400ms pause.
- You can hold an entire back-and-forth conversational session without touching the screen once.

### 📊 4. Real-Time Waveform Visualizer
- The animated waveform dynamically adjusts its bar heights to your actual voice loudness using normalized RMS audio levels from `SpeechRecognizer.onRmsChanged`.

### 📳 5. Haptic Feedback
- Subtle tactile click feedback when the microphone opens and closes so you know exactly when to speak without watching the screen.
