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

`make run` takes the image `localhost/odisee:local` by default, and the texts name the repository `rbe/odisee`. Before, the names were `localhost/odisee26:local` and `rbe/odisee26`. The GitHub repositories already have the new names, so one sentence also names Bookmarks, which was the dashboard. The version is 1.6.1. Out of scope: the routes, the PDF, and the code.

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

- Decided: nothing falls back to the old image name. If wrong: until Odisee is built again under its new name, `make run` says that the image is missing and starts only the API. A checkout of Odisee whose remote `origin` still has the old address builds the old image name; the README says how to change it.

## Review

All six gates passed on this machine with `TOOLS=host` before the last change of texts, and no test was skipped. The pod was not started here, because there is no Podman.

- security: no secret in the diff; the pod, its one port, and the token are unchanged.
- privacy: no personal data in the diff.
- ux-ui-design: no screen; the message of `make run` names the new image and the new checkout.
- api-design: in `shared/openapi.json`, the version and one description changed; `shared/src/generated.ts` has the same description.
- observability: only the message about the missing image has new names.
- performance: no data path changes.
- r-reviewer: five findings. Fixed here: the step for an old checkout of Odisee, the published image that keeps its old name in the README, and the two missing facts in the Plan. The missing line `rule change:` stays open, because the owner has not written words about the new default image. So the merge waits for the owner.
- regression: none, this change fixes no fault.
- plan: proven: `make run` takes `localhost/odisee:local`, read in the `Makefile`.
- plan: proven: no old name is left outside the sentence about the published image, `git grep` over the repository.

Left alone: the image `ghcr.io/rbe/odisee26:latest`, which GitHub does not rename.
