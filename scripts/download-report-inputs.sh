#!/bin/sh
# Download this run's artifacts into build/ so make report can assemble them.
# Names that were not uploaded are recorded. Listing or downloading a present
# artifact must succeed.
set -eu

if [ -z "${GITHUB_RUN_ID:-}" ]; then
  echo "download-report-inputs: GITHUB_RUN_ID is not set; skipping."
  exit 0
fi
if [ -z "${GITHUB_REPOSITORY:-}" ]; then
  echo "download-report-inputs: GITHUB_REPOSITORY is not set." >&2
  exit 1
fi
command -v gh >/dev/null 2>&1 || {
  echo "download-report-inputs: gh is required on PATH." >&2
  exit 1
}

cd "$(dirname "$0")/.."
mkdir -p build/report-input build/job-logs build/libs
absent=build/report-input/absent.txt
errors=build/report-input/download-errors.txt
names=build/report-input/artifact-names.txt
: > "$absent"
: > "$errors"
hard=0

if ! gh api "repos/${GITHUB_REPOSITORY}/actions/runs/${GITHUB_RUN_ID}/artifacts?per_page=100" --jq '.artifacts[].name' > "$names"; then
  echo "download-report-inputs: could not list artifacts for this run." >&2
  exit 1
fi

has_name() {
  grep -F -x -q "$1" "$names"
}

fetch() {
  name=$1
  dest=$2
  log=$(mktemp)
  if gh run download "$GITHUB_RUN_ID" --repo "$GITHUB_REPOSITORY" --name "$name" --dir "$dest" >"$log" 2>&1; then
    cat "$log"
    rm -f "$log"
    return 0
  fi
  cat "$log" >&2
  printf '%s: %s\n' "$name" "$(tr '\n' ' ' < "$log")" >> "$errors"
  rm -f "$log"
  return 1
}

copy_trace() {
  name=$1
  if ! has_name "$name"; then
    printf '%s\n' "$name" >> "$absent"
    return 0
  fi
  dest=$(mktemp -d)
  if fetch "$name" "$dest"; then
    cp -R "$dest"/. build/job-logs/
    echo "downloaded $name"
  else
    hard=1
  fi
  rm -rf "$dest"
}

for name in trace-setup trace-build trace-test trace-docs trace-publish-container trace-publish-github; do
  copy_trace "$name"
done

if has_name shadow-jar; then
  dest=$(mktemp -d)
  if fetch shadow-jar "$dest"; then
    cp -R "$dest"/. build/libs/
    echo "downloaded shadow-jar"
  else
    hard=1
  fi
  rm -rf "$dest"
else
  printf '%s\n' shadow-jar >> "$absent"
fi

if has_name test-output; then
  dest=$(mktemp -d)
  if fetch test-output "$dest"; then
    tarfile=$(find "$dest" -name '*.tar' -type f | head -n 1)
    if [ -n "$tarfile" ]; then
      tar -xf "$tarfile" -C build
      echo "downloaded test-output"
    else
      printf '%s\n' "test-output contained no tar archive" >> "$errors"
      hard=1
    fi
  else
    hard=1
  fi
  rm -rf "$dest"
else
  printf '%s\n' test-output >> "$absent"
fi

if [ "$hard" -ne 0 ]; then
  echo "download-report-inputs: one or more artifacts failed to download." >&2
  exit 1
fi
