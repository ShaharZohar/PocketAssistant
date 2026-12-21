#!/usr/bin/env bash
# start-services.sh - Idempotent launcher for PocketAssistant host services
# Checks Ollama (:11434), LiteLLM (:4000), and Claude Relay Server (:8765),
# starting any service that is currently down.

set -u

REPO_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$REPO_DIR" || exit 1

GREEN='\033[0;32m'
YELLOW='\033[1;33m'
RED='\033[0;31m'
BLUE='\033[0;34m'
NC='\033[0m'

echo -e "${BLUE}======================================================${NC}"
echo -e "${BLUE}   PocketAssistant Host Services Launcher             ${NC}"
echo -e "${BLUE}======================================================${NC}"

# 1. Ollama (:11434)
echo -e "\n${YELLOW}[1/3] Checking Ollama (:11434)...${NC}"
if curl -sf http://127.0.0.1:11434/api/tags >/dev/null 2>&1; then
    echo -e "${GREEN}✓ Ollama is already running.${NC}"
else
    if command -v ollama >/dev/null 2>&1; then
        echo "Starting Ollama (OLLAMA_HOST=0.0.0.0:11434, OLLAMA_CONTEXT_LENGTH=${OLLAMA_CONTEXT_LENGTH:-65536})..."
        nohup env OLLAMA_HOST=0.0.0.0:11434 OLLAMA_CONTEXT_LENGTH="${OLLAMA_CONTEXT_LENGTH:-65536}" ollama serve >/tmp/pocketassistant_ollama.log 2>&1 &
        sleep 2
        if curl -sf http://127.0.0.1:11434/api/tags >/dev/null 2>&1; then
            echo -e "${GREEN}✓ Ollama started (log: /tmp/pocketassistant_ollama.log).${NC}"
        else
            echo -e "${RED}✗ Ollama failed to start. Check /tmp/pocketassistant_ollama.log${NC}"
        fi
    else
        echo -e "${RED}✗ 'ollama' binary not found in PATH.${NC}"
    fi
fi

# 2. LiteLLM Proxy (:4000)
echo -e "\n${YELLOW}[2/3] Checking LiteLLM Proxy (:4000)...${NC}"
if lsof -i :4000 -sTCP:LISTEN >/dev/null 2>&1; then
    echo -e "${GREEN}✓ LiteLLM is already running on :4000.${NC}"
else
    LITELLM_BIN=""
    if [ -x "$REPO_DIR/.venv/bin/litellm" ]; then
        LITELLM_BIN="$REPO_DIR/.venv/bin/litellm"
    elif command -v litellm >/dev/null 2>&1; then
        LITELLM_BIN="$(command -v litellm)"
    fi

    if [ -n "$LITELLM_BIN" ]; then
        echo "Starting LiteLLM Proxy on :4000..."
        nohup "$LITELLM_BIN" --config "$REPO_DIR/scripts/litellm_config.yaml" --port 4000 >/tmp/pocketassistant_litellm.log 2>&1 &
        sleep 3
        if lsof -i :4000 -sTCP:LISTEN >/dev/null 2>&1; then
            echo -e "${GREEN}✓ LiteLLM started on :4000 (log: /tmp/pocketassistant_litellm.log).${NC}"
        else
            echo -e "${RED}✗ LiteLLM failed to start. Check /tmp/pocketassistant_litellm.log${NC}"
        fi
    else
        echo -e "${YELLOW}ℹ LiteLLM not installed (optional for 100% local Claude mode).${NC}"
    fi
fi

# 3. PocketAssistant Relay Server (:8765)
echo -e "\n${YELLOW}[3/3] Checking PocketAssistant Relay Server (:8765)...${NC}"
if curl -sf http://127.0.0.1:8765/health >/dev/null 2>&1; then
    echo -e "${GREEN}✓ Relay Server is already running on :8765.${NC}"
else
    # Clean up any hung process on :8765 if port is bound but /health failed
    STALE_PID="$(lsof -ti :8765 -sTCP:LISTEN 2>/dev/null || true)"
    if [ -n "$STALE_PID" ]; then
        echo "Killing unresponsive process on :8765 (PID $STALE_PID)..."
        kill -9 $STALE_PID 2>/dev/null || true
        sleep 1
    fi

    PYTHON_BIN="python3"
    if [ -x "/opt/homebrew/bin/python3.12" ]; then
        PYTHON_BIN="/opt/homebrew/bin/python3.12"
    fi

    echo "Starting Relay Server on :8765 using $PYTHON_BIN..."
    export CLAUDE_CODE_MAX_OUTPUT_TOKENS="${CLAUDE_CODE_MAX_OUTPUT_TOKENS:-32000}"
    nohup "$PYTHON_BIN" "$REPO_DIR/scripts/claude_relay_server.py" >/tmp/pocketassistant_relay.log 2>&1 &
    sleep 2
    if curl -sf http://127.0.0.1:8765/health >/dev/null 2>&1; then
        echo -e "${GREEN}✓ Relay Server started on :8765 (log: /tmp/pocketassistant_relay.log).${NC}"
    else
        echo -e "${RED}✗ Relay Server failed to start. Check /tmp/pocketassistant_relay.log${NC}"
    fi
fi

echo -e "\n${BLUE}======================================================${NC}"
echo -e "${GREEN}All PocketAssistant services checked!${NC}"
echo -e "Health: $(curl -sf http://127.0.0.1:8765/health || echo 'unavailable')"
echo -e "${BLUE}======================================================${NC}"
