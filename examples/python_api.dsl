# ─────────────────────────────────────────────────────────
# CloudDSL Example — Python Django REST API on GCP
# ─────────────────────────────────────────────────────────

app djangoApi
  cloud gcp
  container python
  replicas 3
  expose 8000
  env DJANGO_SETTINGS_MODULE "config.settings.production"
  env DATABASE_URL "postgresql://user:pass@db:5432/mydb"
  env REDIS_URL "redis://redis:6379/0"
  env SECRET_KEY "your-secret-key-here"
  health "/api/health/"
  volume "/app/media"
  volume "/app/static"
  scale 3 20
