#!/usr/bin/env bash
set -euo pipefail

# Dedicated pre-rollout migration step (Kubernetes Job / VM deploy hook).
# Runs Flyway V1-V6 owned by trip-service BEFORE starting employee-service,
# auth-service, driver-service, or vehicle-service.

REPO_ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
TRIP_DIR="$REPO_ROOT/Java-backend/trip-service"

cd "$TRIP_DIR"
exec ./mvnw -B spring-boot:run \
  "-Dspring-boot.run.arguments=--server.port=0 --spring.main.web-application-type=none --eureka.client.enabled=false --spring.cloud.discovery.enabled=false --app.kafka.enabled=false --spring.flyway.enabled=true"
