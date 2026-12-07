#!/usr/bin/env bash
# Runs ./gradlew with the given arguments, retrying only when Gradle could not resolve a build plugin.
#
# On GitHub runners Gradle intermittently fails within seconds with
#   Plugin [id: 'org.jetbrains.kotlin.multiplatform', ...] was not found in any of the following sources
# while other jobs of the same run resolve that plugin; a second attempt succeeds. Every other failure
# (compile errors, failing tests, dependency verification) is returned at once, never retried.
#
# Usage: tools/ci/gradle-retry.sh <gradle arguments...>
set -uo pipefail
log="$(mktemp)"
for attempt in 1 2 3; do
  ./gradlew "$@" 2>&1 | tee "$log"
  status="${PIPESTATUS[0]}"
  [[ "$status" -eq 0 ]] && exit 0
  if ! grep -q "was not found in any of the following sources" "$log"; then exit "$status"; fi
  echo "::warning::Gradle could not resolve a build plugin (attempt $attempt of 3); retrying"
  sleep 20
done
exit "$status"
