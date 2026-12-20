#!/usr/bin/env bash
# Upload the mod to CurseForge and Modrinth.
#   scripts/publish.sh           build, check and upload
#   scripts/publish.sh --dry     everything except the upload
# Tokens come from $ENV_FILE (default: .env here, else ../.env), never from the command line.
set -euo pipefail
cd "$(dirname "$0")/.."

if [[ -z "${ENV_FILE:-}" ]]; then
    if [[ -f .env ]]; then ENV_FILE=.env; else ENV_FILE=../.env; fi
fi
[[ -f "$ENV_FILE" ]] || { echo "No token file: $ENV_FILE (see .env.example)" >&2; exit 1; }
set -a
# shellcheck disable=SC1090
source "$ENV_FILE"
set +a
for v in CURSEFORGE_ACCESS_TOKEN MODRINTH_ACCESS_TOKEN; do
    [[ -n "${!v:-}" ]] || { echo "$v is not set in $ENV_FILE" >&2; exit 1; }
done

args=()
[[ "${1:-}" == "--dry" ]] && args+=(-Pdry)
export JAVA_HOME="${JAVA_HOME:-/usr/lib/jvm/java-21-openjdk}"
./gradlew build publishMod "${args[@]}" --console=plain
