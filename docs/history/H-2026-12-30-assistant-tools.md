---
id: H-2026-12-30-assistant-tools
title: Tools of E-Rechnung for the assistant of OrgMe
adrs: [ADR-0010, ADR-0011, ADR-2026-12-30-7fx]
skills: [r-develop, r-record, r-jvm, r-node, r-review, r-security, r-privacy, r-ux-ui-design, r-api-design, r-observability, r-performance]
roadmap: []
proposals: []
---

# Tools of E-Rechnung for the assistant of OrgMe

## Plan

The owner chose on 2026-12-30 to finish W-39 of `rbe/finanzdesk`. `r-plan` was not invoked, because rule 17 of the contract fixes the design.

## Develop

`GET /tools` lists five tools. `GET /invoices`, `GET /invoices/{number}`, and `GET /pdfs` are new. A delete now removes the PDFs too. The schema check of the contract knows numbers now. jvm: Java files. node: `shared/`.

## Review

`make gates` passed. security: input checked, no secret. privacy: bank and tax numbers of the seller stay out of the answer. ux-ui-design: no screen. api-design: contract and routes changed together. observability: no new log line. performance: the list reads each invoice once. Findings, fixed: `delete_draft` had no number in its input, a delete left the PDFs, and the file list was too long.

regression: none, this change fixes no released fault.
