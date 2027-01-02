---
id: H-2027-01-02-person-links
title: OrgMe lists and changes the links of the buyers
adrs: [ADR-2027-01-01-swc, ADR-0010]
skills: [r-plan, r-develop, r-review, r-release, r-record, r-jvm, r-security, r-privacy, r-ux-ui-design, r-api-design, r-observability, r-performance]
roadmap: []
proposals: []
---

# OrgMe lists and changes the links of the buyers

## Plan

The program answers every link of a buyer to a person of OrgMe, also of a buyer that no readable invoice names, and moves or removes one link when OrgMe asks. This is [rule 21 of ADR-0001 of rbe/orgme-contract](https://github.com/rbe/orgme-contract/blob/main/docs/adr/ADR-0001.md). Out of scope: the pages of this program, and the pages of OrgMe, which have their own pull request.

- Question: what when two windows change one link? Answer: the change names the id that the owner saw, and the answer is `409` when the link is another one now (rule 21).
- size: normal, because rule 21 of the contract already decides the protocol, and the stored format stays.
- boundary: `PersonLinkStore` owns the links and its lock, `BuyerRoutes` joins them with the buyers of the invoices. The pattern is the optional route with a flag in the health body, as for `GET /persons`.
- rules: [ADR-2027-01-01-swc](../adr/ADR-2027-01-01-swc.md), [ADR-0010](../adr/ADR-0010.md).
- rule change: [ADR-2027-01-01-swc](../adr/ADR-2027-01-01-swc.md), [ADR-0010](../adr/ADR-0010.md): "Build it", 2027-01-02.
- api change: shared/openapi.json: "Build it", 2027-01-02.
- The quoted answer is the choice of the owner on a card that said: "You remove or move a link on the page of a person and see broken links. Changes OrgMe, the contract, Argos, foodie, and erechnung."
- security: two routes behind the token of each route. The three texts have limits, and a wrong body answers `400`.
- privacy: a link holds the name of a person, which `GET /persons` already answers to OrgMe. Nothing leaves the machine.
- ux-ui-design: no screen changes here.
- api-design: GET answers the list, and POST is an action with `204`, `400`, `404`, and `409`, as rule 21 says.
- observability: the routes use the log lines and the error bodies of the other routes.
- performance: one read of the invoice JSON files, as `GET /buyers` and `GET /persons` do.

## Develop

`GET` and `POST /person-links` are in `BuyerRoutes`. `PersonLinkStore.replace` compares and writes the link under one lock. The `key` is the tenant and the customer number. The version is 1.8.0. r-jvm is the language skill.

- Decided: the title of an unused link is the customer number, because no readable invoice gives a name. If wrong: the owner does not recognise the buyer, and the tenant in the text helps.
- Decided: `null` for `to` answers `400`. The check of the body lets `null` pass, so the route checks it itself. If wrong: OrgMe must leave the field out, which it does.

## Review

- plan: proven: every link is listed by title, and one without a readable invoice is unused, test "every link is listed by title, and one without a readable invoice is unused".
- plan: proven: a link moves and goes, also without a readable invoice, test "a link moves to another person and goes, also without a readable invoice".
- plan: proven: `409` when the link is another one now, and nothing changes, test "a link that changed answers 409, and an unknown buyer answers 404".
- plan: proven: the three texts have limits, and `null` is refused, test "a change of a link with a wrong body is refused".
- plan: proven: the flag in the health body, `SubsystemModeTest`, and `404` without a data folder, `BuyerRoutesTest`.
- regression: none, this change fixes no fault.
- security: the limit of `key` was missing. It is 1000 characters now, and the test proves it.
- privacy: no key and no name in a log line.
- ux-ui-design: no screen.
- api-design: the routes and the statuses are those of rule 21. A body above 1 MiB answers `400`, as on the other routes of this program.
- observability: the text of `409` now says what to do.
- performance: a refused change reads the file of the links a second time. The file is small, so this stays.
- Finding, fixed: the check of the body lets `null` pass, and the text of it was "null". The route refuses it now.
- `r-reviewer` read the four repositories of the task together and returned 9 findings. Another session of it read the fixes and found each finding gone.
- methods, names, and pattern: the compare and the write are in `PersonLinkStore` under its lock.
- Gates: editorconfig, format, lint, test, integration, and coverage passed on the host (`TOOLS=host`). A gate that host mode skips has CI as its check.
- Finding, not fixed: one run of `make test` failed in `LoginGateTest`, which this change does not touch. The next run passed. [W-2027-01-02-aeb](../roadmap/W-2027-01-02-aeb.md) holds it.
- Left alone: `/buyers/link` and `/buyers/unlink`, which the page Rechnungen of OrgMe uses.
