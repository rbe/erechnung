---
id: H-2027-01-01-linked-buyers
title: A buyer of the invoices links to a person of OrgMe
adrs: [ADR-2027-01-01-swc, ADR-0010, ADR-0011]
skills: [r-plan, r-develop, r-review, r-jvm, r-node, r-security, r-privacy, r-ux-ui-design, r-api-design, r-observability, r-performance]
roadmap: []
proposals: []
---

# A buyer of the invoices links to a person of OrgMe

## Plan

E-Rechnung stores the link of a buyer to a person of OrgMe, sets and removes it over two routes, and answers `GET /persons`. Out of scope: the page of OrgMe that calls these routes, a link made by the assistant, a link of a seller, and a list of buyers with addresses.

- Question: should persons link to OrgMe? Answer of the owner, 2027-01-01: yes, in all apps, and each app still runs alone.
- Question: link equal names automatically, suggest them, or only by hand? Answer of the owner, 2027-01-01: suggest, and the owner confirms.
- rule change: [ADR-0010](../adr/ADR-0010.md), [ADR-2027-01-01-swc](../adr/ADR-2027-01-01-swc.md): "Persons in all apps (you asked for erechnung and emailtodisk) should link to OrgMe", 2027-01-01.
- size: large, because the change adds a file to the data folder and four routes.
- boundary: `PersonLinkStore` owns the file of the links, `StoredInvoiceJson` reads the invoices, and `BuyerRoutes` checks the input and calls both. The pattern is `InvoiceNumberStore` with its routes.
- plan review: the design is rule 19 of rbe/orgme-contract, which an independent reviewer read against this code (rbe/orgme-contract#74). It added that the customer number is not unique across tenants, and that the link must not go into the invoice JSON.
- security: the routes need the token of OrgMe, the input is checked, and no input names a path.
- privacy: the file holds a customer number and an id. No log line names a buyer or a person.
- ux-ui-design: no page of this repository changes.
- api-design: 200 with the buyer, 400 for a wrong id, 404 for an unknown buyer.
- observability: a damaged file is logged once with its name.
- performance: each request reads the invoice JSON of all numbers, as `GET /invoices` does.

## Develop

- `JsonFile`, `QueryParameter`, and `StoredInvoiceJson` hold code that `InvoiceNumberStore` and `StoredInvoiceRoutes` had, so that the new routes do not repeat it.
- Decided: the link goes when a delete or a change takes the buyer out of its last invoice. If wrong: the owner links the buyer again.
- Decided: a damaged file of the links stops a delete of an invoice before the delete. If wrong: the delete must go on, and the link stays.
- Decided: when the last invoice JSON is damaged, the link stays. If wrong: each delete has to remove all links without an invoice.
- The TypeScript client has no method for the new routes, as it has none for `GET /invoices`. OrgMe calls the routes itself.
- `r-review` runs the gates.

## Review

- gates: all six ran with `TOOLS=host` and passed. Skipped tests: 0. The image tests run in CI.
- security: the routes need the token, the tenant and both texts are checked, and no input names a path.
- privacy: the file holds a tenant, a customer number, and an id. The log names only the file.
- ux-ui-design: no page of this repository changes.
- api-design: 200, 400, and 404 as the plan says, and each answer is checked against the contract.
- observability: a damaged file is logged once with its name.
- performance: each request reads each invoice JSON once. A delete or a change reads them twice, only for a linked buyer.
- method, name, and pattern: the new classes follow `InvoiceNumberStore` and its routes.
- finding, fixed: a draft that changed its buyer left the link of the earlier buyer, and a damaged number state stopped the cleanup after the delete. `LinkCleanup` now checks before the change.
- finding, fixed: a tenant outside the int range hit another tenant, a parser message could reach the log, and a wrong body outside subsystem mode answered 400.
- finding, fixed: no test proved `"persons": true` and the order of the persons.
- finding, fixed: a file name like an invoice, but with no possible number, answered 400. It is an ordinary upload again.
- left alone: a last invoice JSON that is damaged when the invoice is deleted keeps the link (rule 7 names it).
- plan: proven: the link is stored, replaced, removed, and survives a restart, `BuyerRoutesTest`.
- plan: proven: the link is never in the invoice JSON and its file has no file route, `should_keep_the_link_out_of_the_invoice_when_a_buyer_is_linked`.
- plan: proven: `GET /persons` answers the linked buyers in order and at most 200, `BuyerRoutesTest`.
- plan: proven: the link goes with the last invoice, `should_remove_the_link_when_the_last_invoice_is_deleted` and `should_remove_the_link_when_the_last_invoice_names_another_buyer`.
- plan: proven: without a data folder the routes answer 404, `should_answer_404_when_no_data_folder_is_set`.
- regression: none, this change fixes no fault.
