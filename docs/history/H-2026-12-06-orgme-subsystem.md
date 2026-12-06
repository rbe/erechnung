---
id: H-2026-12-06-orgme-subsystem
title: E-Rechnung as an OrgMe subsystem
status: closed
adrs: [ADR-0010]
skills: [r-plan, r-develop, r-jvm, r-node, r-shell, r-security, r-privacy, r-ux-ui-design, r-api-design, r-observability, r-performance, r-release]
roadmap: [W-3]
proposals: [P-3]
---

# E-Rechnung as an OrgMe subsystem

## Plan

Started from proposal P-3, answered by the owner on 2026-12-06. Rules in [ADR-0010](../adr/ADR-0010.md). E-Rechnung owns its data folder; OrgMe only forwards with the token.

## Develop

New: `GET /health`, token file, subsystem mode on port 8082, file routes, error body `{ "error" }`, UI package `erechnung/ui` in German and English, target `make contract-check`. `client/` 0.2.0, JAR 1.1.0. `ContainerImageTest` now checks `IMAGE_PREPARE` for `npm`, not the whole Makefile. Tests carry `id: ADR-0010`. Diff coverage 78 %.

## Review

`make gates` passed with `TOOLS=host`: 184 JUnit and 11 Vitest tests. `make contract-check` passed. No image was built and no pod ran (no Podman). No finding is open.

## Release

PR 56 merged as 9876e1c. The owner set tag `v1.1.0` on 9876e1c. OrgMe pins `github:rbe/erechnung#v1.1.0` (rbe/finanzdesk PR 134). CI setup needs the repository secret `DEPS_TOKEN`.
