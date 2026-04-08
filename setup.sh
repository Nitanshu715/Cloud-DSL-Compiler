#!/usr/bin/env bash
# ─────────────────────────────────────────────────────────────
# CloudDSL VS Code Extension — Setup & Build Script
# ─────────────────────────────────────────────────────────────
# Usage:
#   cd vscode-extension
#   ./setup.sh              Install deps + compile TypeScript
#   ./setup.sh package      Also build .vsix package
#   ./setup.sh install      Build + install extension in VS Code
# ─────────────────────────────────────────────────────────────

set -euo pipefail

GREEN="\033[92m"; YELLOW="\033[93m"; CYAN="\033[96m"; RED="\033[91m"; RST="\033[0m"; BOLD="\033[1m"

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
cd "$SCRIPT_DIR"

echo -e "${CYAN}${BOLD}CloudDSL VS Code Extension — Setup${RST}"
echo -e "${CYAN}━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━${RST}"

# ── Check Node.js ─────────────────────────────────────────────
if ! command -v node &>/dev/null; then
    echo -e "${RED}✗ Node.js not found. Install from https://nodejs.org${RST}"
    exit 1
fi
NODE_VER=$(node --version)
echo -e "  ${GREEN}✓${RST} Node.js $NODE_VER"

# ── Check npm ─────────────────────────────────────────────────
if ! command -v npm &>/dev/null; then
    echo -e "${RED}✗ npm not found.${RST}"
    exit 1
fi
echo -e "  ${GREEN}✓${RST} npm $(npm --version)"

# ── Install dependencies ──────────────────────────────────────
echo ""
echo -e "${YELLOW}==> Installing npm dependencies...${RST}"
npm install
echo -e "  ${GREEN}✓${RST} Dependencies installed"

# ── Compile TypeScript ────────────────────────────────────────
echo ""
echo -e "${YELLOW}==> Compiling TypeScript...${RST}"
npm run compile
echo -e "  ${GREEN}✓${RST} TypeScript compiled → out/"

# ── Copy cloudc.jar if it exists ──────────────────────────────
PARENT_DIR="$(dirname "$SCRIPT_DIR")"
if [ -f "$PARENT_DIR/cloudc.jar" ]; then
    cp "$PARENT_DIR/cloudc.jar" "$SCRIPT_DIR/cloudc.jar"
    JAR_SIZE=$(du -h "$SCRIPT_DIR/cloudc.jar" | cut -f1)
    echo -e "  ${GREEN}✓${RST} cloudc.jar copied (${JAR_SIZE})"
else
    echo -e "  ${YELLOW}⚠${RST}  cloudc.jar not found in parent directory."
    echo -e "     Run ${BOLD}./build.sh${RST} in the project root first, then re-run this script."
    echo -e "     Or set ${BOLD}cloudc.jarPath${RST} in VS Code settings manually."
fi

# ── Package VSIX ──────────────────────────────────────────────
if [ "${1:-}" == "package" ] || [ "${1:-}" == "install" ]; then
    echo ""
    echo -e "${YELLOW}==> Packaging .vsix...${RST}"

    if ! command -v vsce &>/dev/null && ! npx vsce --version &>/dev/null 2>&1; then
        echo -e "  Installing @vscode/vsce..."
        npm install -g @vscode/vsce
    fi

    npx vsce package --no-dependencies 2>&1
    VSIX_FILE=$(ls *.vsix 2>/dev/null | head -1)
    if [ -n "$VSIX_FILE" ]; then
        VSIX_SIZE=$(du -h "$VSIX_FILE" | cut -f1)
        echo -e "  ${GREEN}✓${RST} Built ${VSIX_FILE} (${VSIX_SIZE})"
    fi
fi

# ── Install in VS Code ────────────────────────────────────────
if [ "${1:-}" == "install" ]; then
    echo ""
    echo -e "${YELLOW}==> Installing extension in VS Code...${RST}"
    VSIX_FILE=$(ls *.vsix 2>/dev/null | head -1)
    if [ -z "$VSIX_FILE" ]; then
        echo -e "${RED}✗ No .vsix file found to install.${RST}"
        exit 1
    fi
    if command -v code &>/dev/null; then
        code --install-extension "$VSIX_FILE"
        echo -e "  ${GREEN}✓${RST} Extension installed. Restart VS Code to activate."
    else
        echo -e "  ${YELLOW}⚠${RST}  VS Code CLI ('code') not found."
        echo -e "     Manual install: Extensions panel → ··· → Install from VSIX → ${VSIX_FILE}"
    fi
fi

echo ""
echo -e "${GREEN}${BOLD}✅  Extension setup complete!${RST}"
echo ""
echo -e "${BOLD}Next steps:${RST}"
echo "  1. Open VS Code in the project root:  code ."
echo "  2. Press F5 to launch Extension Development Host"
echo "  3. Open any .dsl file to see syntax highlighting"
echo "  4. Press Ctrl+Shift+B to compile"
echo ""
