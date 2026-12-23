---
id: H-2026-12-23-odisee-pod
title: make run starts a pod with the HTTP API and Odisee
status: started
adrs: [ADR-2026-12-23-fj8]
skills: [r-plan, r-develop, r-jvm, r-shell, r-review, r-security, r-privacy, r-api-design, r-observability, r-record]
roadmap: []
proposals: []
---

# make run starts a pod with the HTTP API and Odisee

## Plan

The owner chose on 2026-12-23: E-Rechnung starts a pod with the existing image of Odisee. [ADR-2026-12-23-fj8](../adr/ADR-2026-12-23-fj8.md) has the rules. Boundary: only `OdiseeConverter` calls Odisee, behind `OdtToPdfConverter`. Out of scope: the OrgMe pod and the launcher.

## Develop

`OdiseeConverter`, `PdfConverters`, `WriterTemplate`, the entry point, `make run`, `make stop`, and `make pod-test`.

## Review

Not invoked yet.

## Release

Not invoked yet.
