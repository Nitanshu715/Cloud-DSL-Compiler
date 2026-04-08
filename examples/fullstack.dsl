# ─────────────────────────────────────────────────────────
# CloudDSL Example — Full-Stack Web Application
# Three apps: frontend, backend API, background worker
# ─────────────────────────────────────────────────────────

app frontend
  cloud aws
  container nginx
  replicas 2
  expose 80
  health "/index.html"

app backend
  cloud aws
  container node
  replicas 3
  expose 5000
  env NODE_ENV "production"
  env MONGO_URI "mongodb://db:27017/myapp"
  env JWT_SECRET "change-me-in-production"
  health "/api/health"
  volume "/data/uploads"
  scale 3 15

app worker
  cloud gcp
  container python
  replicas 2
  expose 8080
  env QUEUE_URL "redis://redis:6379/0"
  env WORKER_CONCURRENCY "4"
  health "/status"
  scale 2 6
