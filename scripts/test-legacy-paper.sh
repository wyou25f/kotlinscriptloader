#!/usr/bin/env bash
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
PAPER_VERSION="${PAPER_VERSION:-1.12.2}"
JAVA_IMAGE="${JAVA_IMAGE:-java11}"
CONTAINER_NAME="ksl-paper-${PAPER_VERSION//./-}-integration"
PLUGIN_DIR="$ROOT/build/paper-integration/plugins"
SERVER_LOG_DIR="$ROOT/build/paper-integration/server-logs"
KSL_JAR="$ROOT/build/libs/KotlinScriptLoader-1.2.2-fat.jar"
INTEGRATION_JAR="$ROOT/build/paper-integration/KSLCompatIntegration.jar"
RESULT_FILE="$PLUGIN_DIR/KSLCompatIntegration/result.txt"
integration_passed=false

cleanup() {
  if [[ "$integration_passed" != "true" ]] && docker container inspect "$CONTAINER_NAME" >/dev/null 2>&1; then
    mkdir -p "$SERVER_LOG_DIR"
    docker logs --tail 300 "$CONTAINER_NAME" > "$SERVER_LOG_DIR/container.log" 2>&1 || true
    docker cp "$CONTAINER_NAME:/data/logs/latest.log" "$SERVER_LOG_DIR/latest.log" 2>/dev/null || true
    echo "----- Paper container logs -----"
    cat "$SERVER_LOG_DIR/container.log" 2>/dev/null || true
    echo "----- Paper latest.log -----"
    cat "$SERVER_LOG_DIR/latest.log" 2>/dev/null || true
  fi
  docker rm -f "$CONTAINER_NAME" >/dev/null 2>&1 || true
}
trap cleanup EXIT

[[ -f "$KSL_JAR" ]] || { echo "Missing self-contained KSL JAR: $KSL_JAR"; exit 1; }
[[ -f "$INTEGRATION_JAR" ]] || { echo "Missing legacy integration plugin JAR: $INTEGRATION_JAR"; exit 1; }

mkdir -p "$PLUGIN_DIR/KSLCompatIntegration" "$SERVER_LOG_DIR"
cp "$KSL_JAR" "$PLUGIN_DIR/KotlinScriptLoader.jar"
cp "$INTEGRATION_JAR" "$PLUGIN_DIR/KSLCompatIntegration.jar"
chmod -R ugo+rwX "$PLUGIN_DIR" "$SERVER_LOG_DIR"

echo "Pulling itzg/minecraft-server:$JAVA_IMAGE"
docker pull "itzg/minecraft-server:$JAVA_IMAGE"

echo "Starting Paper $PAPER_VERSION with Java 11"
docker run -d \
  --name "$CONTAINER_NAME" \
  -e EULA=TRUE \
  -e TYPE=PAPER \
  -e VERSION="$PAPER_VERSION" \
  -e ONLINE_MODE=FALSE \
  -e MEMORY=1G \
  -v "$PLUGIN_DIR:/data/plugins" \
  -v "$SERVER_LOG_DIR:/data/logs" \
  "itzg/minecraft-server:$JAVA_IMAGE"

for attempt in $(seq 1 120); do
  if [[ -f "$RESULT_FILE" ]]; then
    break
  fi
  if ! docker container inspect "$CONTAINER_NAME" >/dev/null 2>&1; then
    echo "Paper container disappeared before KSL enabled."
    exit 1
  fi
  if [[ "$(docker inspect -f '{{.State.Running}}' "$CONTAINER_NAME")" != "true" ]]; then
    echo "Paper exited before KSL enabled."
    docker logs --tail 300 "$CONTAINER_NAME" || true
    exit 1
  fi
  sleep 5
done

if [[ ! -f "$RESULT_FILE" ]]; then
  echo "Timed out waiting for KSL to enable on Paper $PAPER_VERSION."
  docker logs --tail 300 "$CONTAINER_NAME" || true
  exit 1
fi

result="$(cat "$RESULT_FILE")"
if [[ "$result" != "PASS" ]]; then
  echo "Legacy Paper runtime smoke test failed: $result"
  docker logs --tail 300 "$CONTAINER_NAME" || true
  exit 1
fi

integration_passed=true
echo "KSL successfully enabled on Paper $PAPER_VERSION with Java 11."
