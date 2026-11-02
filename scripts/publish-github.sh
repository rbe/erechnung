#!/bin/sh
# Upload the shadow JAR already in build/libs. Does not build it.
set -eu
cd "$(dirname "$0")/.."

if [ -z "${GH_TOKEN:-}" ] && [ -z "${GITHUB_TOKEN:-}" ]; then
  echo "publish-github: set GH_TOKEN or GITHUB_TOKEN with contents:write. The token is not printed." >&2
  exit 1
fi
if [ -z "${RELEASE_TAG:-}" ]; then
  echo "publish-github: set RELEASE_TAG to an existing GitHub release tag." >&2
  exit 1
fi
if [ -z "${GH_TOKEN:-}" ]; then
  GH_TOKEN="${GITHUB_TOKEN}"
  export GH_TOKEN
fi
command -v gh >/dev/null 2>&1 || {
  echo "publish-github: gh is required on PATH." >&2
  exit 1
}

jar=$(sh scripts/shadow-jar-path.sh)
echo "publish-github: uploading $jar to release $RELEASE_TAG"
gh release upload "$RELEASE_TAG" "$jar" --clobber
echo "publish-github: uploaded $jar to release $RELEASE_TAG"
