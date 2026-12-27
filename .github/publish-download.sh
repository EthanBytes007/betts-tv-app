#!/bin/bash
# Points the direct download link at a new version. The link is a file on the "apk" branch, because
# the Downloader app on a TV can't follow GitHub's own "latest release" link. The branch only ever
# holds the newest version, so the repository doesn't grow with each release.
# Usage: publish-download.sh <apk file> <version>
set -euo pipefail
apk=$(realpath "$1"); version=$2
work=$(mktemp -d); export GIT_INDEX_FILE="$work/index"
blob=$(git hash-object -w "$apk")
readme=$(printf 'The newest Betts.TV app for a direct download. Each release replaces it.\n\nThis is %s.\n' "$version" | git hash-object -w --stdin)
git update-index --add --cacheinfo "100644,$blob,betts-tv.apk" --cacheinfo "100644,$readme,README.md"
author=(-c user.name="Betts.TV" -c user.email="actions@users.noreply.github.com")
commit=$(git "${author[@]}" commit-tree "$(git write-tree)" -m "Betts.TV $version, for a direct download")
git push --force origin "$commit:refs/heads/apk"
