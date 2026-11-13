#!/bin/sh
# Print MAJOR.MINOR.PATCH-RUN for this commit.
# MAJOR.MINOR.PATCH is the nearest reachable tag vMAJOR.MINOR.PATCH, without the v.
# RUN is GITHUB_RUN_NUMBER. Missing either one fails the publish. Nothing is invented.
set -eu

script_dir=$(CDPATH= cd -- "$(dirname "$0")" && pwd)
# shellcheck disable=SC1091
. "$script_dir/valid-publish-version.sh"

repo=${PUBLISH_REPO:-$(CDPATH= cd -- "$script_dir/.." && pwd)}
cd -- "$repo"
unset GIT_DIR
unset GIT_WORK_TREE

run=${GITHUB_RUN_NUMBER:-}
case $run in
  ''|*[!0-9]*|0)
    echo "publish-version: GITHUB_RUN_NUMBER must be a positive integer. Refusing to invent a build number." >&2
    exit 1
    ;;
esac

is_component() {
  case $1 in
    0|[1-9]|[1-9][0-9]*)
      return 0
      ;;
    *)
      return 1
      ;;
  esac
}

version_is_newer() {
  # True when $1.$2.$3 is a higher MAJOR.MINOR.PATCH than $4.$5.$6.
  if [ "$1" -gt "$4" ]; then
    return 0
  fi
  if [ "$1" -lt "$4" ]; then
    return 1
  fi
  if [ "$2" -gt "$5" ]; then
    return 0
  fi
  if [ "$2" -lt "$5" ]; then
    return 1
  fi
  if [ "$3" -gt "$6" ]; then
    return 0
  fi
  return 1
}

if ! git rev-parse --is-inside-work-tree >/dev/null 2>&1; then
  echo "publish-version: $repo is not a git checkout. Refusing to invent a version." >&2
  exit 1
fi

tags=$(mktemp)
trap 'rm -f "$tags"' EXIT
git tag --merged HEAD > "$tags"

best_tag=
best_dist=
best_major=
best_minor=
best_patch=

while IFS= read -r tag || [ -n "$tag" ]; do
  [ -n "$tag" ] || continue
  case $tag in
    v*) ;;
    *) continue ;;
  esac
  bare=${tag#v}
  old_ifs=$IFS
  IFS=.
  set -f
  # shellcheck disable=SC2086
  set -- $bare
  set +f
  IFS=$old_ifs
  [ "$#" -eq 3 ] || continue
  is_component "$1" || continue
  is_component "$2" || continue
  is_component "$3" || continue
  if ! dist=$(git rev-list --count "${tag}..HEAD" 2>/dev/null); then
    continue
  fi
  case $dist in
    ''|*[!0-9]*) continue ;;
  esac
  take=0
  if [ -z "$best_tag" ]; then
    take=1
  elif [ "$dist" -lt "$best_dist" ]; then
    take=1
  elif [ "$dist" -eq "$best_dist" ] && version_is_newer "$1" "$2" "$3" "$best_major" "$best_minor" "$best_patch"; then
    take=1
  fi
  if [ "$take" -eq 1 ]; then
    best_tag=$tag
    best_dist=$dist
    best_major=$1
    best_minor=$2
    best_patch=$3
  fi
done < "$tags"

if [ -z "$best_tag" ]; then
  echo "publish-version: no vMAJOR.MINOR.PATCH tag is reachable from HEAD. Refusing to invent a version." >&2
  exit 1
fi

publish_version=$(printf '%s.%s.%s-%s' "$best_major" "$best_minor" "$best_patch" "$run")
if ! valid_publish_version "$publish_version"; then
  echo "publish-version: refusing to publish $publish_version." >&2
  exit 1
fi
printf '%s\n' "$publish_version"
