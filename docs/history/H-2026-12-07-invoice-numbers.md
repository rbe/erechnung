---
id: H-2026-12-07-invoice-numbers
title: Invoice numbers, the sent mark, and the XML for an Odisee PDF
status: closed
adrs: [ADR-0011]
skills: [r-plan, r-develop, r-review, r-release, r-jvm, r-node, r-security, r-privacy, r-ux-ui-design, r-api-design, r-observability, r-performance]
roadmap: [W-4]
proposals: [P-4]
---

# Invoice numbers, the sent mark, and the XML for an Odisee PDF

## Plan

Started from proposal P-4. The owner answered on 2026-12-07: only the last deleted number is freed, `M` is 1 to 9 and `NN` 00 to 99, and `ZZZZ` grows past 9999. Rules in [ADR-0011](../adr/ADR-0011.md).

## Develop

New: package `domain/numbering`, `InvoiceNumberStore`, `InvoiceNumberRoutes`, and `TemplateInvoiceService.embedValidatedZugferdXml`. Routes `POST /invoice-numbers`, `POST /invoices/{number}/sent`, `DELETE /invoices/{number}`, and `POST /invoices/embed`. Contract, cases, and client 0.3.0 changed. JAR 1.2.0.

## Review

`make gates` passed with `TOOLS=host`: 214 JUnit and 11 Vitest tests, diff coverage 95 %. `npm test` passed in `shared/` and `client/`. No image was built (no Podman). No finding.

## Release

PR 66 merged as 2687fec.
