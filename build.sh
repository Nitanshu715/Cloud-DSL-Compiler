#!/usr/bin/env bash
# ─────────────────────────────────────────────────────────────
# CloudDSL Compiler — Build & Run Script
# Usage: ./build.sh                  (compile only)
#        ./build.sh run examples/simple.dsl
#        ./build.sh run examples/fullstack.dsl --debug
# ─────────────────────────────────────────────────────────────

set -euo pipefail

SRC_ROOT="src/main/java"
OUT_DIR="out"
JAR="cloudc.jar"
MAIN="com.cloudc.cli.CloudC"

GREEN="\033[92m"
RED="\033[91m"
YELLOW="\033[93m"
CYAN="\033[96m"
RESET="\033[0m"
BOLD="\033[1m"

echo -e "${CYAN}${BOLD}CloudDSL Compiler — Build System${RESET}"
echo -e "${CYAN}━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━${RESET}"

# ── Check Java ────────────────────────────────────────────────
if ! command -v javac &> /dev/null; then
    echo -e "${RED}✗ javac not found. Install JDK 21+:${RESET}"
    echo "  Ubuntu/Debian : sudo apt install default-jdk"
    echo "  macOS (Brew)  : brew install openjdk@21"
    echo "  Windows       : https://adoptium.net"
    exit 1
fi

JAVA_VER=$(javac -version 2>&1 | grep -oP '\d+' | head -1)
echo -e "  ${GREEN}✓${RESET} javac found: $(javac -version 2>&1)"

if [ "$JAVA_VER" -lt 17 ]; then
    echo -e "${RED}✗ Java 17+ required (found Java $JAVA_VER)${RESET}"
    exit 1
fi

# ── Compile ───────────────────────────────────────────────────
echo ""
echo -e "${YELLOW}==> Compiling Java sources...${RESET}"

mkdir -p "$OUT_DIR"

# Collect all .java files
SOURCES=$(find "$SRC_ROOT" -name "*.java" | tr '\n' ' ')

javac \
    -d "$OUT_DIR" \
    -source 17 \
    -target 17 \
    --enable-preview \
    -encoding UTF-8 \
    $SOURCES 2>&1

echo -e "  ${GREEN}✓${RESET} Compiled $(find "$SRC_ROOT" -name "*.java" | wc -l) source files → ${OUT_DIR}/"

# ── Package JAR ───────────────────────────────────────────────
echo ""
echo -e "${YELLOW}==> Packaging JAR...${RESET}"

# Create manifest
cat > "$OUT_DIR/MANIFEST.MF" << EOF
Manifest-Version: 1.0
Main-Class: $MAIN
EOF

jar cfm "$JAR" "$OUT_DIR/MANIFEST.MF" -C "$OUT_DIR" .

JAR_SIZE=$(du -h "$JAR" | cut -f1)
echo -e "  ${GREEN}✓${RESET} Built ${JAR} (${JAR_SIZE})"

echo ""
echo -e "${GREEN}${BOLD}✅  Build successful!${RESET}"
echo ""
echo -e "${BOLD}Run it:${RESET}"
echo "  java --enable-preview -jar $JAR examples/simple.dsl"
echo "  java --enable-preview -jar $JAR examples/fullstack.dsl --debug"
echo "  java --enable-preview -jar $JAR examples/simple.dsl --target k8s --out ./output"
echo ""

# ── Optional: run immediately ─────────────────────────────────
if [ "${1:-}" == "run" ] && [ -n "${2:-}" ]; then
    echo -e "${CYAN}==> Running compiler on ${2}...${RESET}"
    echo ""
    java --enable-preview -jar "$JAR" "${@:2}"
fi
