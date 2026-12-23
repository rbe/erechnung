---
id: H-2026-12-23-odisee-pod
title: make run starts a pod with the HTTP API and Odisee
status: closed
adrs: [ADR-2026-12-23-fj8]
skills: [r-plan, r-develop, r-jvm, r-shell, r-review, r-security, r-privacy, r-api-design, r-observability, r-record]
roadmap: []
proposals: []
---

# make run starts a pod with the HTTP API and Odisee

## Plan

The owner chose on 2026-12-23 that E-Rechnung starts a pod with the existing image of Odisee. Boundary: only `OdiseeConverter` calls Odisee, behind `OdtToPdfConverter`. The rules are in [ADR-2026-12-23-fj8](../adr/ADR-2026-12-23-fj8.md).

## Develop

`OdiseeConverter`, `PdfConverters`, `WriterTemplate`, the entry point, `make run`, `make stop`, and `make pod-test`.

## Review

`make gates` passed. security: a JSON error quoted the file, fixed. [W-2026-12-23-g26](../roadmap/W-2026-12-23-g26.md) waits. privacy: filled templates left the shared volume. api-design: the contract names Odisee. observability: a wrong `ODISEE_URL` gives one message. performance: answers have a limit. ux-ui-design: no screen.

Not run: Odisee of today, because its published image is too old. `make pod-test` passed with a stand-in for its HTTP routes and the LibreOffice of the published image.

## Release

The merge of the branch `feature/project-thread-frq42c` into `master` ships this slice.
