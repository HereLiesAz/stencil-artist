#!/usr/bin/env bash
# Tests of the CI's own scripts and rules. Run from the repository root: bash tools/tests/ci-scripts-test.sh
set -euo pipefail
work="$(mktemp -d)"
trap 'rm -rf "$work"' EXIT
fail() { echo "::error::$1"; exit 1; }

# A private font inside a jar, inside a directory, must be found; a clean jar must pass.
mkdir -p "$work/bad/lib" "$work/good/lib"
python3 - "$work" <<'PY'
import sys, zipfile
for folder, entry in (("bad", "font/cavier.ttf"), ("good", "font/azrienoch_vf.ttf")):
    with zipfile.ZipFile(f"{sys.argv[1]}/{folder}/lib/app.jar", "w") as jar:
        jar.writestr(entry, b"x")
PY
if tools/ci/assert-public-artifacts.sh "$work/bad" >/dev/null; then fail "a jar holding font/cavier.ttf passed"; fi
tools/ci/assert-public-artifacts.sh "$work/good" >/dev/null || fail "a clean jar failed"

# Jobs that hold id-token: write install Python packages by hash only.
if grep -E '\bpip"? install\b' .github/workflows/ci.yml | grep -v -- '--require-hashes --only-binary=:all: -r '; then
  fail "ci.yml installs Python packages without hashes"
fi
echo "CI script tests passed"
