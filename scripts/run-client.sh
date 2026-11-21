#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
PROJECT_DIR="$(cd "$SCRIPT_DIR/.." && pwd)"

MODE="gui"
for arg in "$@"; do
    case "$arg" in
        --tui)
            MODE="tui"
            ;;
        --gui)
            MODE="gui"
            ;;
        --help|-h)
            cat <<EOF
Uso: $0 [--tui | --gui] [--host <ip>] [--port <puerto>] [--theme mocha|latte] [--name <etiqueta>] [--work-date DD/MM/AAAA]

Ejemplos:
  $0 --gui --host 127.0.0.1 --port 5050 --theme mocha --name Maq1-GUI
  $0 --tui --host 192.168.1.50 --port 5050 --theme latte --name Maq2-TUI
EOF
            exit 0
            ;;
    esac
done

if [[ "$MODE" == "tui" ]]; then
    JAR_PATH="$PROJECT_DIR/client-tui/target/vacunas-client-tui.jar"
    if [[ ! -f "$JAR_PATH" ]]; then
        echo "Compilando cliente TUI..."
        (cd "$PROJECT_DIR" && mvn -q -pl client-tui -am package -DskipTests)
    fi
    exec java -jar "$JAR_PATH" "$@"
else
    # Necesario en Hyprland/Wayland (XWayland) para evitar ventanas Swing vacías
    export _JAVA_AWT_WM_NONREPARENTING=1

    JAR_PATH="$PROJECT_DIR/client-gui/target/vacunas-client-gui.jar"
    if [[ ! -f "$JAR_PATH" ]]; then
        echo "Compilando cliente GUI..."
        (cd "$PROJECT_DIR" && mvn -q -pl client-gui -am package -DskipTests)
    fi
    exec java \
        -Dawt.useSystemAAFontSettings=on \
        -Dswing.aatext=true \
        -jar "$JAR_PATH" \
        "$@"
fi
