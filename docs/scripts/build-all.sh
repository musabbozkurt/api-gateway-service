#!/bin/bash

# Run mvn clean install in all Maven project directories
# Uses the Java version from the repo-root .java-version file — auto-detected by maven-env.sh (SDKMAN, JAVA_HOME, or system defaults)

source "$(dirname "$0")/maven-env.sh"

echo "Using JAVA_HOME: $JAVA_HOME"
echo "Java version:"
java -version
echo ""

BASE_DIR="$(cd "$(dirname "$0")/../.." && pwd)"

MAVEN_DIRS=(
  "api-gateway"
  "brokerage-provider"
  "inventory-management-service"
  "kafka-debezium-service"
  "mb-modulith"
  "notification-service"
  "openai-service"
  "payment-service"
  "post-quantum-crypto-service"
  "service-registry"
  "spring-config-server"
  "stock-exchange-service"
  "student-service"
  "swagger-application"
)

FAILED_MODULES=()

for dir in "${MAVEN_DIRS[@]}"; do
  if [ ! -d "$BASE_DIR/$dir" ]; then
    echo "⚠️  Skipping $dir (directory not found)"
    continue
  fi
  echo ""
  echo "=========================================="
  echo "Building: $dir"
  echo "=========================================="
  cd "$BASE_DIR/$dir" && ./mvnw clean install
  if [ $? -ne 0 ]; then
    echo "❌ FAILED: $dir"
    FAILED_MODULES+=("$dir")
  else
    echo "✅ SUCCESS: $dir"
  fi
done

echo ""
echo "=========================================="
echo "Build Summary"
echo "=========================================="
if [ ${#FAILED_MODULES[@]} -eq 0 ]; then
  echo "✅ All modules built successfully."
else
  echo "❌ The following modules failed:"
  for mod in "${FAILED_MODULES[@]}"; do
    echo "   - $mod"
  done
  exit 1
fi
