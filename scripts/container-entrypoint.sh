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

# make run and make pod-test set PORT. The image then serves the API on that port of its
# container (docs/adr/ADR-2026-12-23-fj8.md). The pod publishes it on 127.0.0.1 of the host only.
if [ -n "${PORT:-}" ] && [ "$*" = "--help" ]; then
  set -- --serve --host 0.0.0.0 --port "$PORT"
fi

# The server listens with HTTPS only (docs/adr/ADR-0010.md rule 4). The certificate is
# tls/cert.pem and the key is tls/key.pem, in ORGME_SUBSYSTEM_DIR, else in the working
# directory. When a file is missing or the certificate has expired, write a new
# self-signed certificate for 127.0.0.1 and localhost. The key gets mode 0600.
write_certificate() {
  tls_dir="${ORGME_SUBSYSTEM_DIR:-$PWD}/tls"
  if [ -f "$tls_dir/cert.pem" ] && [ -f "$tls_dir/key.pem" ] \
    && openssl x509 -checkend 0 -noout -in "$tls_dir/cert.pem" >/dev/null 2>&1; then
    return 0
  fi
  mkdir -p "$tls_dir"
  (
    umask 077
    openssl req -x509 -newkey rsa:2048 -nodes -days 3650 -subj "/CN=localhost" \
      -addext "subjectAltName=IP:127.0.0.1,DNS:localhost" \
      -keyout "$tls_dir/key.pem" -out "$tls_dir/cert.pem" >/dev/null 2>&1
  )
  chmod 600 "$tls_dir/key.pem"
  chmod 644 "$tls_dir/cert.pem"
}

for argument in "$@"; do
  if [ "$argument" = "--serve" ] || [ "$argument" = "-s" ]; then
    write_certificate
    break
  fi
done

if [ -x /opt/erechnung/erechnung ]; then
  exec /opt/erechnung/erechnung "$@"
fi

exec java -XX:+UseSerialGC -XX:TieredStopAtLevel=1 -jar /opt/erechnung/erechnung.jar "$@"
