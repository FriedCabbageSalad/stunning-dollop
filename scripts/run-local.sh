#!/usr/bin/env bash
set -euo pipefail

# Keep this plugin version in sync with the jib-maven-plugin version in the service POMs.
JIB=com.google.cloud.tools:jib-maven-plugin:3.5.1

echo "Building modules"
mvn -B -DskipTests install

echo "Building images"
mvn -B -pl order-service,inventory-service -DskipTests "$JIB:dockerBuild"

echo "Starting the stack"
docker compose --profile apps up -d

bash scripts/wait-for-health.sh http://localhost:8080/actuator/health 120
bash scripts/wait-for-health.sh http://localhost:8081/actuator/health 120

echo
echo "Stack is up."
echo "  Order API:     http://localhost:8080/swagger-ui.html"
echo "  Inventory API: http://localhost:8081/swagger-ui.html"
echo "  Smoke test:    bash scripts/smoke.sh"
echo "  Stop:          docker compose --profile apps down -v"