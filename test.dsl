app myFirstApp
  cloud aws
  container node
  replicas 2
  expose 3000
  env NODE_ENV "production"
  health "/health"