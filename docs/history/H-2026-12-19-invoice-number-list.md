---
id: H-2026-12-19-invoice-number-list
title: List of the given invoice numbers with their sent mark
status: closed
adrs: [ADR-0011]
skills: [r-plan, r-develop, r-jvm, r-node, r-api-design, r-record, r-review]
roadmap: []
proposals: []
---

# List of the given invoice numbers with their sent mark

## Plan

The owner chose on 2026-12-19 that the invoice page of OrgMe lists each invoice as draft or sent. The file routes cannot read `.invoice-numbers/`, so `GET /invoice-numbers` lists each given number that was not deleted, with its sent mark ([ADR-0011](../adr/ADR-0011.md) rule 9). Subsystem mode only. No buyer data, no new listener, no new log line.

## Develop

`NumberRange.issued()`, `InvoiceNumberStore.ranges()`, the route in `InvoiceNumberRoutes`, `shared/openapi.json` (version 1.3.0), the generated types, and `listInvoiceNumbers()` of the client.

## Review

`TOOLS=host make gates` passed: 225 JUnit tests and 11 Vitest tests. Maven Central answered 429, so the gates ran three times. Not run: `make image`.

## Release

The merge of the branch `claude/project-thread-f80av5` into `master` ships this slice.
