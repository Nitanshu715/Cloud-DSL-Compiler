#!/usr/bin/env bash
# CloudDSL Compiler — Quick Run  (Java 21 JRE, no build needed)
SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
exec java "$SCRIPT_DIR/CloudDSLCompiler.java" "$@"
