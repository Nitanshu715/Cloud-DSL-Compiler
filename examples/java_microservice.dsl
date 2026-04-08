# ─────────────────────────────────────────────────────────
# CloudDSL Example — Java Spring Boot Microservice on Azure
# ─────────────────────────────────────────────────────────

app paymentService
  cloud azure
  container java
  replicas 4
  expose 8080
  env SPRING_PROFILES_ACTIVE "production"
  env JAVA_OPTS "-Xmx512m -Xms256m"
  env DB_HOST "sqlserver.database.windows.net"
  env STRIPE_KEY "sk_live_xxxx"
  health "/actuator/health"
  scale 4 16

app notificationService
  cloud azure
  container java
  replicas 2
  expose 9090
  env SPRING_PROFILES_ACTIVE "production"
  env KAFKA_BOOTSTRAP_SERVERS "kafka:9092"
  health "/actuator/health"
  scale 2 8
