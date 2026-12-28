#!/usr/bin/env bash
# Stop hook: Claude cannot finish while the offline Gradle check fails.
# Gradle writes to a file first. Piping it straight into head would hide its
# exit status and could kill the build after 50 lines.
input=$(cat)
cd "${CLAUDE_PROJECT_DIR:-.}" || exit 0

[ -x ./gradlew ] || exit 0
# Already continuing because of this hook: let Claude stop and report the failure.
grep -Eq '"stop_hook_active"[[:space:]]*:[[:space:]]*true' <<<"$input" && exit 0
# Nothing that affects the build has changed since the last commit.
[ -n "$(git status --porcelain -- '*.kt' '*.kts' '*.xml' '*.toml' '*.properties' 2>/dev/null)" ] || exit 0

log=$(mktemp)
trap 'rm -f "$log"' EXIT
if ! ./gradlew check --offline >"$log" 2>&1; then
  { echo "./gradlew check --offline failed:"; grep -E '^e: |FAILED|error:|What went wrong' -A3 "$log" | head -50; } >&2
  exit 2
fi
