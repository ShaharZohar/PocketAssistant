#!/usr/bin/env bash
set -e

GREEN='\033[0;32m'
BLUE='\033[0;34m'
YELLOW='\033[1;33m'
RED='\033[0;31m'
NC='\033[0m'

echo -e "${BLUE}======================================================${NC}"
echo -e "${BLUE}   Tri-Brain Multi-Agent Environment Diagnostics      ${NC}"
echo -e "${BLUE}   (Antigravity + Claude Code + Local Ollama Models)  ${NC}"
echo -e "${BLUE}======================================================${NC}\n"

# 1. Check Ollama
echo -e "${YELLOW}[1/4] Checking Ollama Service...${NC}"
if curl -s http://localhost:11434/api/tags > /dev/null 2>&1; then
    echo -e "${GREEN}✓ Ollama daemon is running on http://localhost:11434${NC}"
    echo "  Installed models:"
    curl -s http://localhost:11434/api/tags | python3 -c '
import sys, json
data = json.load(sys.stdin)
for m in data.get("models", []):
    print(f"   • {m[\"name\"]} (Size: {m.get(\"size\", 0)/(1024**3):.1f} GB)")
' 2>/dev/null || echo "   (Run in user terminal to list models)"
else
    echo -e "${YELLOW}ℹ Could not reach Ollama at http://localhost:11434 directly from this shell.${NC}"
    echo "  (In Antigravity IDE, Ollama is connected natively via the Ollama MCP server)."
fi

# 2. Check Node & Claude Code CLI
echo -e "\n${YELLOW}[2/4] Checking Node.js & Claude Code CLI...${NC}"
if command -v node >/dev/null 2>&1; then
    echo -e "${GREEN}✓ Node.js installed: $(node -v)${NC}"
else
    echo -e "${RED}✗ Node.js is not installed.${NC}"
fi

if command -v claude >/dev/null 2>&1; then
    echo -e "${GREEN}✓ Claude Code CLI detected at: $(which claude)${NC}"
else
    echo -e "${YELLOW}ℹ Claude Code CLI is not in PATH or not globally installed.${NC}"
    echo "  To install Claude Code, run:"
    echo "    npm install -g @anthropic-ai/claude-code"
    echo "  Or run directly with npx:"
    echo "    npx @anthropic-ai/claude-code"
fi

# 3. Check LiteLLM (Optional local proxy for Claude Code -> Ollama)
echo -e "\n${YELLOW}[3/4] Checking Local Proxy Options (LiteLLM)...${NC}"
if command -v litellm >/dev/null 2>&1; then
    echo -e "${GREEN}✓ LiteLLM CLI is installed ($(which litellm))${NC}"
    echo "  You can run Claude Code completely locally on Ollama via scripts/run-claude-ollama.sh"
else
    echo -e "${YELLOW}ℹ LiteLLM not installed (optional).${NC}"
    echo "  If you want Claude Code to use local Ollama models directly as its backend, run:"
    echo "    pip install litellm"
fi

# 4. Antigravity Configuration
echo -e "\n${YELLOW}[4/4] Checking Antigravity Configuration...${NC}"
if [ -f "GEMINI.md" ] && [ -f "CLAUDE.md" ] && [ -f "AGENTS.md" ]; then
    echo -e "${GREEN}✓ Workspace rules files present (GEMINI.md, CLAUDE.md, AGENTS.md)${NC}"
else
    echo -e "${RED}✗ Missing rules files in workspace root.${NC}"
fi

if [ -f ".mcp.json" ]; then
    echo -e "${GREEN}✓ MCP server configuration (.mcp.json) present for Claude Code & Antigravity${NC}"
fi

echo -e "\n${GREEN}======================================================${NC}"
echo -e "${GREEN}   Environment check completed successfully!         ${NC}"
echo -e "${GREEN}======================================================${NC}"
