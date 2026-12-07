---
id: H-2026-12-07-invoice-numbers
title: Invoice numbers, the sent mark, and the XML for an Odisee PDF
status: started
adrs: [ADR-0011]
skills: [r-plan, r-security, r-privacy, r-ux-ui-design, r-api-design, r-observability, r-performance]
roadmap: [W-4]
proposals: [P-4]
---

# Invoice numbers, the sent mark, and the XML for an Odisee PDF

## Plan

Started from proposal [P-4](../proposals/P-4.md), which the owner answered on 2026-12-06 and 2026-12-07. The owner asked to build it on 2026-12-07. The rules are in [ADR-0011](../adr/ADR-0011.md). The branch is `claude/project-thread-q5gbaz`, the branch that the cloud session must use, not the slug.

Questions that [P-4](../proposals/P-4.md) left to `r-plan`, answered by the owner on 2026-12-07:

- Which free number does the next invoice get when a deleted number is not the last one? Only the last number is freed. A deleted number in the middle stays a gap. The other choices were the lowest free number first, and no number freed at all.
- Which values may `M` and `NN` take? `M` is a digit from 1 to 9, and `NN` is `00` to `99`. The other choices were `M` from 0 to 9, and `M` a letter.
- What happens after `ZZZZ` reaches 9999? The running number grows to five or more digits, so the numbers stay consecutive. The other choice was `409` and a new range.

Choices of the agent, which the owner can change: a sent number cannot be deleted (`409`); a second sent mark answers the same as the first; when the last number is deleted and the number before it was deleted earlier, that number is free too; the state lives in `.invoice-numbers/` so that the file routes cannot reach it.

Boundary and pattern: the domain layer owns the rules of a number and of a range as values without I/O (`InvoiceNumber`, `NumberRange`). The application layer owns the state files in the data folder and the HTTP routes, and only it calls the domain classes. `POST /invoices/embed` reuses `InvoiceJson`, `PdfUtils.isPdfA3`, `TemplateZugferdExporter`, and `ZugferdValidation` of the domain layer without a change of them.

Declined: one counter file without the sent and deleted lists, because a delete must know whether a number was sent.

- security: a listener with new routes, behind the token of [ADR-0010](../adr/ADR-0010.md); the number in a path must match the form of [ADR-0011](../adr/ADR-0011.md) rule 1, tenant and range are bounded integers, and the state folder is out of reach of the file routes.
- privacy: the invoice JSON holds names and addresses of buyers; it stays in the data folder, and no log line holds a field of it.
- ux-ui-design: no screen in this slice; the OrgMe invoice page is out of scope.
- api-design: resources `invoice-numbers` and `invoices/{number}`; `201` for a new number, `200` for the sent mark, `204` for a delete, `404` for an unknown number, `409` for a delete of a sent number; `shared/openapi.json`, `shared/contract/cases.json`, and `client/` change with the handler; the one handler in `InvoiceHttpServer.handle` turns each error into the body of [ADR-0010](../adr/ADR-0010.md) rule 2.
- observability: each new number, sent mark, and delete writes one info line with the number; an unexpected failure keeps its cause in the log.
- performance: one state file per tenant and range of at most some kilobytes, read and written once per call.

Out of scope: the OrgMe invoice page, the PDF itself, the tenant workbook of [ADR-0003](../adr/ADR-0003.md), and LibreOffice in the image.

## Develop

New in the domain layer: the package `domain/numbering` with `InvoiceNumber`, `NumberRangeKey`, `NumberRange`, and three exceptions. New in the application layer: `InvoiceNumberStore`, which keeps `.invoice-numbers/<M><NN>.json`, and `InvoiceNumberRoutes` for `POST /invoice-numbers`, `POST /invoices/{number}/sent`, and `DELETE /invoices/{number}`. `TemplateInvoiceService` has the new method `embedValidatedZugferdXml` for `POST /invoices/embed`; it shares the embed, validate, and move steps with the Writer-template path. `shared/openapi.json`, `shared/contract/cases.json`, `shared/src/generated.ts`, and `client/` have the four routes. The client has `issueInvoiceNumber`, `markInvoiceSent`, `deleteInvoice`, and `embedXml`. The JAR and the UI package are 1.2.0, the client is 0.3.0. Tests carry `id: ADR-0011`. The language skills were `r-jvm` and `r-node`.

The tests of `shared/` (6) and `client/` (7) passed with `npm test` in each folder. No Make target runs them.

## Review

`make gates` passed with `TOOLS=host` on JDK 25 and Node 24: editorconfig, format, lint, test (214 JUnit tests and 11 Vitest tests), integration (no entry), and coverage (95 % of 208 changed lines; 9 lines not covered, in `TemplateInvoiceService`, `InvoiceNumberRoutes`, and `NumberRange`). `make contract-check`, `make links-check`, and `make test-ids` passed. `make project-report` lists only [ADR-0006](../adr/ADR-0006.md) with no test; it is a rule about how to write tests. No image was built and no pod ran, because the session has no Podman.

- security: the new routes sit behind the token check of `InvoiceHttpServer.handle`; the number in a path must match `[0-9]+` and then the form of [ADR-0011](../adr/ADR-0011.md) rule 1; tenant and range are bounded in `NumberRangeKey`; the state folder `.invoice-numbers` answers `400` on the file routes (test `should_hide_the_state_when_the_file_routes_are_called`).
- privacy: no log line holds a field of the invoice JSON; the log lines name only invoice numbers.
- ux-ui-design: no screen changed.
- api-design: `201`, `200`, `204`, `404`, `409`, and `400` as planned; contract, cases, generated types, and client changed in the same change; one error handler.
- observability: one info line for each new number, sent mark, and delete; unexpected failures keep their cause in the log through the existing handler.
- performance: one state file per tenant and range, read and written once per call under one lock; 20 parallel calls gave 20 distinct numbers in the test.

No finding. Left alone: the README line that names `erechnung-1.0.0.jar`, and the text "contract version 1" that `orgme-contract-check` prints.

## Release

Not invoked yet.
