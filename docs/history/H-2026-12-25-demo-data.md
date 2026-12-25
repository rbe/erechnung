---
id: H-2026-12-25-demo-data
title: make demo-data writes invented invoices
status: open
adrs: [ADR-0010]
skills: [r-plan, r-record, r-develop, r-jvm, r-review]
roadmap: []
proposals: []
---

# make demo-data writes invented invoices

## Plan

On 2026-12-25 the owner asked for test data for ernaehrung, dashboard, erechnung, and odisee26, after the test data of OrgMe worked.

## Develop

jvm: the language skill. `DemoData` of the test sources writes the invoices through the code of the server, so the numbers, the gap, and the sent marks are real. It is not in the JAR.

## Review

OrgMe made the PDF of each of the three drafts with odisee26 and this server, and `POST /invoices/check` found the two that were checked valid. security, privacy: invented data, and a folder without the marker stays unchanged. performance: under 30 seconds with the Gradle start. ux-ui-design, api-design: no screen and no route. observability: one line for each run. Not run: the pod on the Mac.
