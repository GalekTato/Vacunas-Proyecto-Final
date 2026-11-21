#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
PROJECT_DIR="$(cd "$SCRIPT_DIR/.." && pwd)"
JAR_PATH="$PROJECT_DIR/server/target/vacunas-server.jar"

if [[ "${1:-}" == "--help" || "${1:-}" == "-h" ]]; then
    echo "Uso: $0 [--bind 0.0.0.0] [--port 5050] [--data-file ruta] [--workers 8] [--max-clients 64]"
    exit 0
fi

if [[ ! -f "$JAR_PATH" ]]; then
    echo "Compilando servidor..."
    (cd "$PROJECT_DIR" && mvn -q -pl server -am package -DskipTests)
fi

HAS_DATA_FILE=false
for arg in "$@"; do
    if [[ "$arg" == "--data-file" ]]; then
        HAS_DATA_FILE=true
        break
    fi
done

EXTRA_ARGS=()
if [[ "$HAS_DATA_FILE" == "false" ]]; then
    EXTRA_ARGS=(--data-file "$PROJECT_DIR/server/data/pacientes.txt")
fi

exec java \
    -Dorg.slf4j.simpleLogger.showThreadName=true \
    -Dorg.slf4j.simpleLogger.showDateTime=true \
    -Dorg.slf4j.simpleLogger.dateTimeFormat="HH:mm:ss.SSS" \
    -jar "$JAR_PATH" \
    "${EXTRA_ARGS[@]}" \
    "$@"
