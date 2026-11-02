#!/bin/sh
# Run a command, stream its output, and keep a copy. Exit with the command's status.
# Usage: run-logged.sh <logfile> command [args...]
set -eu

if [ "$#" -lt 2 ]; then
  echo "run-logged: usage: run-logged.sh <logfile> command [args...]" >&2
  exit 2
fi

log=$1
shift
mkdir -p "$(dirname "$log")"
status_file="${log}.status"
rm -f "$status_file"

# The pipeline's status is tee's. The command writes its own status beside the log.
{ set +e; "$@"; echo $? > "$status_file"; } 2>&1 | tee "$log"

if [ ! -f "$status_file" ]; then
  echo "run-logged: command did not record a status" >&2
  exit 1
fi
status=$(cat "$status_file")
rm -f "$status_file"
exit "$status"
