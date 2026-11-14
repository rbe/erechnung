#!/bin/sh
# A published image tag or GitHub release name: MAJOR.MINOR.PATCH-RUN.
# RUN is a positive integer. A v* name or a sha tag is not a publish version.

valid_publish_version() {
  printf '%s\n' "$1" | awk -F- '
    function component(value) {
      return value ~ /^(0|[1-9][0-9]*)$/
    }
    NF == 2 && split($1, parts, ".") == 3 && component(parts[1]) && component(parts[2]) && component(parts[3]) && $2 ~ /^[1-9][0-9]*$/ {
      found = 1
    }
    END { exit (found ? 0 : 1) }
  '
}
