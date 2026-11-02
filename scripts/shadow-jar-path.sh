#!/bin/sh
# Print the path of the one shadow JAR in build/libs.
set -eu
if [ -n "${1:-}" ]; then
  cd "$1"
else
  cd "$(dirname "$0")/.."
fi

count=0
jar=
for f in build/libs/erechnung-*.jar; do
  case "$f" in
    *'erechnung-*.jar')
      echo "No shadow JAR in build/libs. Run make build first." >&2
      exit 1
      ;;
    *-original.jar)
      ;;
    *)
      count=$((count + 1))
      jar=$f
      ;;
  esac
done
if [ "$count" -ne 1 ]; then
  echo "Expected one shadow JAR in build/libs, found $count." >&2
  exit 1
fi
printf '%s\n' "$jar"
