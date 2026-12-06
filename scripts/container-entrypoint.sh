#!/bin/sh
# Start E-Rechnung. A later native image can drop a binary at /opt/erechnung/erechnung.
# Until then this runs the tested shadow JAR on the JRE. Serial GC and C1-only
# compilation keep this short-lived CLI from paying for a long-running server.
set -eu

# In the OrgMe pod the image runs its default command (--help) with
# ORGME_SUBSYSTEM_DIR set. It then serves the API (docs/adr/ADR-0010.md rule 6).
if [ -n "${ORGME_SUBSYSTEM_DIR:-}" ] && [ "$*" = "--help" ]; then
  set -- --serve
fi

if [ -x /opt/erechnung/erechnung ]; then
  exec /opt/erechnung/erechnung "$@"
fi

exec java -XX:+UseSerialGC -XX:TieredStopAtLevel=1 -jar /opt/erechnung/erechnung.jar "$@"
