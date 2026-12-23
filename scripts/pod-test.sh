#!/bin/sh
# make pod-test runs this in the pod of E-Rechnung and Odisee, from the image of curl.
# It makes the example invoice with POST /invoices/from-template and checks the PDF.
# id: ADR-2026-12-23-fj8
set -eu

data=build/pod-test
odisee=https://127.0.0.1:8080/odisee

# Waits until a server answers, at most 120 seconds. The certificates are self-signed.
wait_for() {
  tries=0
  until curl -fsSk "$1" >/dev/null 2>&1; do
    tries=$((tries + 1))
    if [ "$tries" -ge 60 ]; then
      printf '%s\n' "pod-test: no answer from $1" >&2
      exit 1
    fi
    sleep 2
  done
}

# Posts a JSON body to E-Rechnung and fails when the answer does not hold a text.
expect_answer() {
  answer=$(curl -sSk -H 'Content-Type: application/json' -d "$2" "$APP_URL$1")
  case "$answer" in
    *"$3"*) printf '%s\n' "pod-test: $1 passed" ;;
    *)
      printf '%s\n' "pod-test: $1 answered $answer" >&2
      exit 1
      ;;
  esac
}

rm -f "$data/invoice.pdf"
cp examples/invoice.json examples/invoice-template.odt "$data/"
wait_for "$APP_URL/health"
wait_for "$odisee/ready"
expect_answer /invoices/from-template \
  '{"json":"invoice.json","template":"invoice-template.odt","output":"invoice.pdf"}' '"output"'
expect_answer /invoices/check '{"file":"invoice.pdf"}' '"valid":true'
