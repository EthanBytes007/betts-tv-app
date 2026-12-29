#!/bin/bash
# Checks and packs both parts into live/. "app" is what TVs download, "starter" is put on a Roku once.
set -euo pipefail
cd "$(dirname "$0")"
v=$(sed -n 's/.*return "\([0-9.]*[a-z0-9.-]*\)".*/\1/p' app/source/shared.brs | head -1)
[ "$v" = "$(awk -F= '/^(major|minor|build)_version/{printf "%s%s",s,$2;s="."}' app/manifest)" ] || { echo "The version in app/manifest and shared.brs differ"; exit 1; }
pack() { (cd "$1"; rm -f "../live/$2"; find . -type f ! -name '.*' | sort | sed 's|^\./||' | TZ=UTC zip -q -X -9 "../live/$2" -@); }
pack app "betts-tv-$v.zip"
pack starter "betts-tv-starter.zip"
printf '{\n  "version": "%s",\n  "app": "https://raw.githubusercontent.com/EthanBytes007/betts-tv-app/roku/live/betts-tv-%s.zip"\n}\n' "$v" "$v" > "live/${1:-roku}.json"
cat "live/${1:-roku}.json"; ls -la live
