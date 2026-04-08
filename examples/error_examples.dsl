# ─────────────────────────────────────────────────────────
# CloudDSL Error Examples — Run these to see error messages
# Each block shows a different category of error
# ─────────────────────────────────────────────────────────

# ── UNCOMMENT ONE BLOCK AT A TIME TO TEST EACH ERROR ──────

# ── LEXICAL ERROR (Phase 1) ───────────────────────────────
# Illegal character '@' in app name:
#
# app @badName
#   cloud aws
#   container node
#
# Expected output:
#   [LEXICAL ERROR] Line 2, Col 5: Unexpected character '@'

# ── SYNTAX ERROR (Phase 2) ────────────────────────────────
# Wrong cloud provider — not in (aws|azure|gcp):
#
# app myApp
#   cloud heroku
#   container node
#
# Expected output:
#   [SYNTAX ERROR] Line 3, Col 9: Expected cloud provider (aws|azure|gcp), got 'heroku'

# ── SYNTAX ERROR — missing app name ──────────────────────
# 'app' keyword but no identifier follows:
#
# app
#   cloud aws
#   container node
#
# Expected output:
#   [SYNTAX ERROR] Line 2, Col 3: Expected application name (IDENTIFIER), got 'cloud'

# ── SEMANTIC ERROR (Phase 3) — missing cloud ─────────────
# Mandatory 'cloud' directive absent:
#
# app myApp
#   container node
#   replicas 2
#
# Expected output:
#   [SEMANTIC ERROR] Line 1, Col 1: App 'myApp' missing mandatory 'cloud' directive

# ── SEMANTIC ERROR — port out of range ───────────────────
# Port 99999 exceeds maximum (65535):
#
# app myApp
#   cloud aws
#   container node
#   expose 99999
#
# Expected output:
#   [SEMANTIC ERROR] Line 4, Col 3: Port 99999 is out of range (1–65535)

# ── SEMANTIC ERROR — scale max < min ─────────────────────
#
# app myApp
#   cloud aws
#   container node
#   scale 10 2
#
# Expected output:
#   [SEMANTIC ERROR]: scale max (2) must be >= min (10)

# ── WARNING — single replica ──────────────────────────────
# This is VALID but generates a warning:
#
app warningDemo
  cloud aws
  container node
  replicas 1
  expose 3000
  health "/health"

# Expected output:
#   [WARNING]: App 'warningDemo' has replicas=1 — no fault tolerance. Consider >= 2.
#   Compilation still SUCCEEDS with warnings.
