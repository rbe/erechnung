---
id: H-2027-01-01-odisee-name
title: The pod takes the image localhost/odisee:local
adrs: [ADR-2026-12-23-fj8, ADR-2026-12-30-7fx, ADR-0011]
skills: [r-plan, r-develop, r-review, r-record, r-jvm, r-shell]
roadmap: []
proposals: []
---

# The pod takes the image localhost/odisee:local

## Plan

`make run` takes the image `localhost/odisee:local` by default, and the texts name the repository `rbe/odisee`. Before, the names were `localhost/odisee26:local` and `rbe/odisee26`. The GitHub repository already has the new name. Out of scope: the routes, the PDF, and the code.

- size: normal, because a default of the Makefile changes, and the other changes are texts.
- boundary: `ODISEE_IMAGE` in the Makefile alone names the image; the code knows only `ODISEE_URL`.
- security: no listener, no secret, no input changes.
- privacy: no personal data.
- ux-ui-design: no screen. `make run` still says which image is missing.
- api-design: one description text in `shared/openapi.json` changes. No route and no body changes.
- observability: the message about the missing image names the new image and the new checkout.
- performance: no data path changes.

## Develop

The Makefile, the texts, and the version 1.6.1 changed. Java changed only in comments. The language skills are `r-jvm` and `r-shell`.

- Decided: nothing falls back to the old image name. If wrong: until Odisee is built again under its new name, `make run` says that the image is missing and starts only the API.

## Review

Not invoked yet.
