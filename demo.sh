#!/usr/bin/env bash
# ─────────────────────────────────────────────────────────────
# CloudDSL Compiler — Full Feature Demo
# ─────────────────────────────────────────────────────────────
# Shows all compiler features for viva/patent demonstration:
#   • Token stream output (Phase 1)
#   • AST display       (Phase 4)
#   • Warnings          (Phase 3)
#   • Optimizer notes   (Phase 5)
#   • All 3 outputs     (Phase 6)
#   • Error detection   (all tiers)
#   • Multi-app compile
# ─────────────────────────────────────────────────────────────

set -e

JAVA=/usr/lib/jvm/java-21-openjdk-amd64/bin/java
# Fallback to PATH java
if ! command -v "$JAVA" &>/dev/null 2>&1; then JAVA=java; fi

COMPILER="$(dirname "$0")/CloudDSLCompiler.java"
EXAMPLES="$(dirname "$0")/examples"
OUT_DIR="/tmp/cloudc-demo"

GRN="\033[92m"; YLW="\033[93m"; CYN="\033[96m"; RED="\033[91m"
BLU="\033[94m"; RST="\033[0m"; BOLD="\033[1m"; DIM="\033[2m"

sep() { echo -e "${CYN}${BOLD}━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━${RST}"; }
step() { echo -e "\n${YLW}${BOLD}▶  $1${RST}"; }

clear
echo -e "${CYN}${BOLD}"
cat << 'BANNER'
  ██████╗██╗      ██████╗ ██╗   ██╗██████╗  ██████╗
 ██╔════╝██║     ██╔═══██╗██║   ██║██╔══██╗██╔════╝
 ██║     ██║     ██║   ██║██║   ██║██║  ██║██║
 ██║     ██║     ██║   ██║██║   ██║██║  ██║██║
 ╚██████╗███████╗╚██████╔╝╚██████╔╝██████╔╝╚██████╗
  ╚═════╝╚══════╝ ╚═════╝  ╚═════╝ ╚═════╝  ╚═════╝
BANNER
echo -e "${RST}${DIM}  CloudDSL Compiler v1.0  |  Full Feature Demo${RST}"
echo -e "${DIM}  Nitanshu Tak  •  SAP ID: 500121943  •  UPES  •  Patent Pending${RST}"
sep
sleep 1

# ── Demo 1: Simple compile ────────────────────────────────────
step "DEMO 1 — Simple Node.js App (all 3 targets)"
echo -e "${DIM}  Input file: examples/simple.dsl${RST}"
echo ""
cat "$EXAMPLES/simple.dsl"
echo ""
sleep 1
"$JAVA" "$COMPILER" "$EXAMPLES/simple.dsl" --out "$OUT_DIR/demo1"
sep

# ── Demo 2: Debug mode — token stream + AST ───────────────────
step "DEMO 2 — Debug Mode (Token Stream + AST)"
echo -e "${DIM}  Shows Phase 1 tokens and Phase 4 AST${RST}\n"
sleep 1
"$JAVA" "$COMPILER" "$EXAMPLES/simple.dsl" --debug --target dockerfile --out "$OUT_DIR/demo2"
sep

# ── Demo 3: Multi-app full-stack compile ─────────────────────
step "DEMO 3 — Multi-App Full-Stack (3 apps × 3 outputs = 9 files)"
echo -e "${DIM}  Input file: examples/fullstack.dsl${RST}\n"
sleep 1
"$JAVA" "$COMPILER" "$EXAMPLES/fullstack.dsl" --out "$OUT_DIR/demo3"
sep

# ── Demo 4: Single target only ────────────────────────────────
step "DEMO 4 — Single Target Compilation (Kubernetes YAML only)"
sleep 1
"$JAVA" "$COMPILER" "$EXAMPLES/python_api.dsl" --target k8s --out "$OUT_DIR/demo4"
echo ""
echo -e "${DIM}  Generated Kubernetes manifest:${RST}"
echo -e "${DIM}  ─────────────────────────────────${RST}"
head -30 "$OUT_DIR/demo4/djangoApi/k8s.yaml"
sep

# ── Demo 5: Error detection ───────────────────────────────────
step "DEMO 5 — Three-Tier Error Detection"
echo ""

echo -e "${BLU}  → Phase 1: LEXICAL ERROR${RST}"
echo -e "${DIM}  Input: app @illegal cloud aws${RST}"
"$JAVA" "$COMPILER" <(echo "app @illegal cloud aws") --target dockerfile --out /tmp/e1 2>&1 | grep -E "ERROR|FAILED" || true
sleep 0.5

echo ""
echo -e "${BLU}  → Phase 2: SYNTAX ERROR${RST}"
echo -e "${DIM}  Input: app myApp cloud heroku container node${RST}"
"$JAVA" "$COMPILER" <(echo "app myApp
cloud heroku
container node") --target dockerfile --out /tmp/e2 2>&1 | grep -E "ERROR|FAILED" || true
sleep 0.5

echo ""
echo -e "${BLU}  → Phase 3: SEMANTIC ERROR${RST}"
echo -e "${DIM}  Input: app myApp (missing cloud + container)${RST}"
"$JAVA" "$COMPILER" <(echo "app myApp
expose 99999") --target dockerfile --out /tmp/e3 2>&1 | grep -E "ERROR|FAILED" || true
echo ""
sep

# ── Demo 6: Warning demo ──────────────────────────────────────
step "DEMO 6 — Semantic Warning (single replica, privileged port)"
sleep 1
"$JAVA" "$COMPILER" "$EXAMPLES/error_examples.dsl" --target dockerfile --out "$OUT_DIR/demo6"
sep

# ── Final summary ─────────────────────────────────────────────
echo ""
echo -e "${GRN}${BOLD}✅  Demo Complete!${RST}"
echo ""
echo -e "${BOLD}All generated files:${RST}"
find "$OUT_DIR" -type f | sort | while read -r f; do
    size=$(wc -c < "$f")
    echo -e "  ${GRN}✓${RST}  ${f#"$OUT_DIR"/}  ${DIM}(${size} bytes)${RST}"
done
echo ""
echo -e "${DIM}Output directory: $OUT_DIR${RST}"
echo ""
echo -e "${CYN}${BOLD}CloudDSL Compiler — 6-Phase Compilation Pipeline${RST}"
echo -e "  ① Lexical Analysis   → Token stream with line/col positions"
echo -e "  ② Syntax Analysis    → Recursive descent, EBNF grammar"
echo -e "  ③ Semantic Analysis  → Symbol table, 3-tier error detection"
echo -e "  ④ IR / AST           → Typed node hierarchy, target-independent"
echo -e "  ⑤ Optimisation       → Defaults injection, auto-scale inference"
echo -e "  ⑥ Code Generation    → Dockerfile + Kubernetes YAML + AWS Script"
echo ""
