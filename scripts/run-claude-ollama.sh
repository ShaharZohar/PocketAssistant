#!/usr/bin/env bash
# run-claude-ollama.sh
# Launcher to run Claude Code with Local Ollama integration

set -e

GREEN='\033[0;32m'
BLUE='\033[0;34m'
YELLOW='\033[1;33m'
RED='\033[0;31m'
NC='\033[0m'

MODEL="${1:-qwen2.5:7b}"
PORT=4000

echo -e "${BLUE}======================================================${NC}"
echo -e "${BLUE}     Claude Code + Local Ollama Environment          ${NC}"
echo -e "${BLUE}======================================================${NC}"
echo "Selected Local Model: $MODEL"

# Verify Ollama is running
if ! curl -s http://localhost:11434/api/tags > /dev/null 2>&1; then
    echo -e "${RED}Error: Ollama is not responding on http://localhost:11434${NC}"
    echo "Please start Ollama first (e.g., 'ollama serve' or open Ollama app)."
    exit 1
fi

echo -e "\nChoose how you want to run Claude Code:"
echo "1) Hybrid Mode: Claude (Anthropic API) + Local Ollama MCP Tools (Default)"
echo "2) 100% Local Mode: Route Claude Code entirely through Ollama via LiteLLM"
read -p "Select option [1 or 2, default 1]: " OPTION
OPTION=${OPTION:-1}

if [ "$OPTION" = "2" ]; then
    echo -e "\n${YELLOW}Setting up 100% Local Mode via LiteLLM proxy...${NC}"
    if ! command -v litellm >/dev/null 2>&1; then
        echo -e "${RED}LiteLLM is not installed.${NC}"
        echo "Run: pip install litellm"
        exit 1
    fi
    
    echo "Starting LiteLLM proxy bridging Anthropic API -> ollama/$MODEL on port $PORT..."
    litellm --model "ollama/$MODEL" --port $PORT --drop_params > /tmp/litellm_claude.log 2>&1 &
    LITELLM_PID=$!
    
    # Ensure cleanup on exit
    trap "kill $LITELLM_PID 2>/dev/null || true" EXIT INT TERM
    
    echo "Waiting for LiteLLM proxy to initialize..."
    sleep 3
    
    echo -e "${GREEN}✓ LiteLLM proxy running (PID: $LITELLM_PID).${NC}"
    echo "Launching Claude Code pointing to http://localhost:$PORT..."
    
    export ANTHROPIC_BASE_URL="http://localhost:$PORT"
    export ANTHROPIC_API_KEY="local-ollama"
    export CLAUDE_CODE_MAX_OUTPUT_TOKENS="${CLAUDE_CODE_MAX_OUTPUT_TOKENS:-32000}"
    
    if command -v claude >/dev/null 2>&1; then
        claude "$@"
    else
        npx @anthropic-ai/claude-code "$@"
    fi
else
    echo -e "\n${GREEN}Launching Claude Code in Hybrid Mode...${NC}"
    echo "Claude Code will use its standard API and access local Ollama tools via MCP (.mcp.json)."
    if command -v claude >/dev/null 2>&1; then
        claude "$@"
    else
        npx @anthropic-ai/claude-code "$@"
    fi
fi
