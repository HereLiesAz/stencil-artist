#!/usr/bin/env bash
# Fails when a PUBLIC build artifact carries data or fonts that must not be redistributed.
#
#   prodes_stencil, cavier   private brand fonts; only a build made with -PprivateBrandFonts=true may carry them.
#   *.js.map                 the web source map, which is not published.
#
# Jars inside a directory (the desktop package keeps its classes and resources in them) are listed too.
#
# Usage: tools/ci/assert-public-artifacts.sh <dir-or-apk-or-aab-or-zip>...
set -euo pipefail
forbidden='prodes_stencil|(^|/)cavier|\.js\.map$'
status=0
for target in "$@"; do
  if [[ -d "$target" ]]; then
    listing="$(cd "$target" && find . -type f | sed 's#^\./##')"
    while IFS= read -r jar; do
      if entries="$(unzip -Z1 "$target/$jar")"; then
        listing+=$'\n'"$(sed "s#^#$jar/#" <<<"$entries")"
      else
        echo "::error::unreadable jar: $target/$jar"; status=1
      fi
    done < <(grep -E '\.jar$' <<<"$listing" || true)
  elif [[ -f "$target" ]]; then
    listing="$(unzip -Z1 "$target")"
  else
    echo "::error::artifact not found: $target"; status=1; continue
  fi
  [[ -n "$listing" ]] || { echo "::error::artifact is empty: $target"; status=1; continue; }
  if hits="$(grep -Ei "$forbidden" <<<"$listing")"; then
    echo "::error::$target contains files that must not be public:"; echo "$hits"; status=1
  else
    echo "OK: $target carries no private font or source map ($(wc -l <<<"$listing") files)."
  fi
done
exit $status
