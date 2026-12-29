#!/bin/bash
# Checks and packs both parts into live/. "app" is what TVs download, "starter" is put on a Roku once.
# Usage: ./build.sh [roku|roku-beta]   which list of versions to change (roku is everyone)
set -euo pipefail
cd "$(dirname "$0")"
v=$(sed -n '/function appVersion/,/end function/s/.*return "\(.*\)".*/\1/p' app/components/Shared.brs)
[ "${v%%-*}" = "$(awk -F= '/^(major|minor|build)_version/{printf "%s%s",s,$2;s="."}' app/manifest)" ] || { echo "The version in app/manifest and Shared.brs differ"; exit 1; }
pack() { rm -f "live/$2"; (cd "$1"; find . -type f ! -name '.*' | sort | sed 's|^\./||' | TZ=UTC zip -q -X -9 "../live/$2" -@); }
pack app "betts-tv-$v.zip"
[ -f live/betts-tv-starter.zip ] && [ "${STARTER:-}" != 1 ] || pack starter "betts-tv-starter.zip"
printf '{\n  "version": "%s",\n  "app": "https://raw.githubusercontent.com/EthanBytes007/betts-tv-app/roku/live/betts-tv-%s.zip"\n}\n' "$v" "$v" > "live/${1:-roku-beta}.json"
echo "$v: $(stat -c %s "live/betts-tv-$v.zip") bytes in ${1:-roku-beta}.json"
