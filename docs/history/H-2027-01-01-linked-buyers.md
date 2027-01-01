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
- Decided: the link goes when the last invoice of its buyer is deleted. If wrong: the owner links the buyer again.
- Decided: a damaged file of the links stops a delete of an invoice before the delete. If wrong: the delete must go on, and the link stays.
- Decided: a customer number that `PUT /files` changes leaves the old link in the file. The routes do not show it, and it returns only with the same customer number and tenant. If wrong: each write of an invoice file has to compare the buyers.
- The TypeScript client has no method for the new routes, as it has none for `GET /invoices`. OrgMe calls the routes itself.
- `r-review` runs the gates.

## Review

Not invoked yet.
