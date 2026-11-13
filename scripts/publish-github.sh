#!/bin/sh
# Upload the shadow JAR already in build/libs.
# The release name is MAJOR.MINOR.PATCH-RUN from scripts/publish-version.sh.
# Does not build the JAR and does not publish a v* tag or a sha tag.
set -eu
cd "$(dirname "$0")/.."
. ./scripts/valid-publish-version.sh

version=$(sh scripts/publish-version.sh)
if ! valid_publish_version "$version"; then
  echo "publish-github: refusing release name $version." >&2
  exit 1
fi
case $version in
  v*)
    echo "publish-github: refusing a v* release name." >&2
    exit 1
    ;;
esac

if [ -z "${GH_TOKEN:-}" ] && [ -z "${GITHUB_TOKEN:-}" ]; then
  echo "publish-github: set GH_TOKEN or GITHUB_TOKEN with contents:write. The token is not printed." >&2
  exit 1
fi
if [ -z "${GH_TOKEN:-}" ]; then
  GH_TOKEN=${GITHUB_TOKEN}
  export GH_TOKEN
fi
command -v gh >/dev/null 2>&1 || {
  echo "publish-github: gh is required on PATH." >&2
  exit 1
}

jar=$(sh scripts/shadow-jar-path.sh)
logdir=build/job-logs
mkdir -p "$logdir"
printf 'release_tag=%s\n' "$version" > "$logdir/release-tag.txt"
ensure=$logdir/release-ensure.log
: > "$ensure"
if gh release view "$version" >"$ensure" 2>&1; then
  echo "release $version already exists" | tee -a "$ensure"
else
  gh release create "$version" --title "$version" --notes "E-Rechnung ${version}" >"$ensure" 2>&1
  echo "created release $version" | tee -a "$ensure"
fi
cat "$ensure"
echo "publish-github: uploading $jar to release $version"
gh release upload "$version" "$jar" --clobber
echo "publish-github: uploaded $jar to release $version"
