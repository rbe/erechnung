---
id: H-2026-12-13-pod-https
title: Serve HTTPS only, also in the OrgMe pod
status: closed
adrs: [ADR-0007, ADR-0010]
skills: [r-develop, r-jvm, r-record]
roadmap: []
proposals: []
---

# Serve HTTPS only, also in the OrgMe pod

## Plan

`r-plan` was not invoked. The owner decided on 2026-12-13: a container serves HTTPS only, also in the OrgMe pod (contract version 3 of rbe/orgme-contract).

## Develop

`--serve` listens with HTTPS only, on port 8449 (from rbe/erechnung#86) or 8082 in subsystem mode. `TlsCertificate` loads `tls/cert.pem` and `tls/key.pem`. The entry point writes a self-signed certificate with `openssl`. `/health` answers contract 3. The file routes hide `tls`.

## Review

`TOOLS=host make gates` passed in a cloud session on JDK 21 with a temporary init script, because the host has no JDK 25. Tests start the server with HTTPS and trust only a test certificate. No image was built.

## Release

The merge of the branch `claude/project-thread-liuxgr` into `master` ships this slice.
