# ─────────────────────────────────────────────────────────
# CloudDSL Example — Simple Node.js App
# ─────────────────────────────────────────────────────────

app blogApp
  cloud aws
  container node
  replicas 2
  expose 3000
  env NODE_ENV "production"
  env DB_URL "mongodb://localhost:27017/blog"
  health "/api/health"
  scale 2 8
