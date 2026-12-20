#!/usr/bin/env bash
# Build the mod, put it in the test copy of the Wold's Vaults instance, and optionally launch it.
#   scripts/deploy-test.sh            build + copy
#   scripts/deploy-test.sh --launch   build + copy + start the instance in Prism
#   scripts/deploy-test.sh --log      show jeitree / error lines from the test instance's latest.log
set -euo pipefail

cd "$(dirname "$0")/.."
DEFAULT_INSTANCE="Wold's Vaults - JEI Tree Test"
INSTANCE="${JEITREE_INSTANCE:-$DEFAULT_INSTANCE}"
INST_DIR="$HOME/.local/share/PrismLauncher/instances/$INSTANCE"
MODS="$INST_DIR/minecraft/mods"
LOG="$INST_DIR/minecraft/logs/latest.log"

if [[ "${1:-}" == "--log" ]]; then
    grep -nE 'jeitree|Recipe Tree for JEI|Exception|Caused by' "$LOG" | grep -vE 'ExceptionInInitializer.*OptiFine' | tail -60
    exit 0
fi

[[ -d "$MODS" ]] || { echo "Test instance not found: $INST_DIR" >&2; exit 1; }

JAVA_HOME="${JAVA_HOME:-/usr/lib/jvm/java-21-openjdk}" ./gradlew build --console=plain -q
JAR=$(ls -t build/libs/jeitree-*.jar | grep -v sources | head -1)

rm -f "$MODS"/jeitree-*.jar
cp "$JAR" "$MODS/"
echo "Installed $(basename "$JAR") into $INSTANCE"

if [[ "${1:-}" == "--launch" ]]; then
    prismlauncher -l "$INSTANCE" >/dev/null 2>&1 &
    echo "Launching $INSTANCE (log: $LOG)"
fi
