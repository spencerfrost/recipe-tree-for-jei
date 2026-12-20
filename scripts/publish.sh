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
# Upload only to sites that have a project ID in gradle.properties (and a token).
prop() { sed -n "s/^$1=//p" gradle.properties | tr -d '[:space:]'; }
targets=()
for site in curseforge modrinth; do
    token="${site^^}_ACCESS_TOKEN"
    if [[ -z "$(prop "${site}_id")" ]]; then
        echo "Skipping $site: no ${site}_id in gradle.properties"; unset "$token"
    elif [[ -z "${!token:-}" ]]; then
        echo "$token is not set in $ENV_FILE" >&2; exit 1
    else
        targets+=("$site")
    fi
done
[[ ${#targets[@]} -gt 0 ]] || { echo "Nothing to upload to." >&2; exit 1; }
echo "Uploading to: ${targets[*]}${1:+ ($1)}"

args=()
[[ "${1:-}" == "--dry" ]] && args+=(-Pdry)
export JAVA_HOME="${JAVA_HOME:-/usr/lib/jvm/java-21-openjdk}"
./gradlew build publishMod "${args[@]}" --console=plain
