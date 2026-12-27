#!/bin/bash
# Replaces everything on a branch that only holds files for TVs to download.
#   apk       the direct download link. The Downloader app on a TV can't follow GitHub's own
#             "latest release" link, so the newest version is kept here too.
#   channels  beta.json, which tells TVs on beta updates what the newest beta is
# Each time takes the place of the last, so the repository doesn't grow.
# Usage: publish-files.sh <branch> <message> <file>...
set -euo pipefail
branch=$1; message=$2; shift 2
work=$(mktemp -d); export GIT_INDEX_FILE="$work/index"
for file in "$@"; do
  git update-index --add --cacheinfo "100644,$(git hash-object -w "$(realpath "$file")"),$(basename "$file")"
done
readme=$(printf '%s\n\nReplaced each time a version is published, by .github/publish-files.sh on the main branch.\n' "$message" | git hash-object -w --stdin)
git update-index --add --cacheinfo "100644,$readme,README.md"
author=(-c user.name="Betts.TV" -c user.email="actions@users.noreply.github.com")
commit=$(git "${author[@]}" commit-tree "$(git write-tree)" -m "$message")
git push --force origin "$commit:refs/heads/$branch"
