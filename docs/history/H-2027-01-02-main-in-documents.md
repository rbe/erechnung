---
id: H-2027-01-02-main-in-documents
title: The documents name main as the default branch
adrs: []
skills: [r-plan, r-record, r-develop, r-review]
roadmap: []
proposals: []
---

# The documents name main as the default branch

## Plan

The default branch of the repository is `main`, and the documents still named `master`. The owner asked for the correction on 2027-01-02. Out of scope: the files of the installed skills, which name `master` only as a fallback or in an example.

- size: small, because the change touches 1 file outside `docs/` and only text.

## Develop

`README.md`, `docs/index.md`, and `docs/pipeline-rules.md` name `main`. No language skill was needed, because only documents changed.

- Decided: nothing without the owner.

## Review

- security: does not apply, only documents changed.
- privacy: does not apply, only documents changed.
- ux-ui-design: does not apply, only documents changed.
- api-design: does not apply, only documents changed.
- observability: does not apply, only documents changed.
- performance: does not apply, only documents changed.
- gates: editorconfig, format, lint, test, integration, and coverage passed. `test` skipped 0 tests. `integration` says unknown, because there is no integration entry. They ran with the tools of the machine and JDK 25, not in Podman.
- review: the independent reader found nothing. A search finds no other place that names `master` as a default branch.
- plan: proven: the documents name `main`, `README.md`, `docs/index.md`, and `docs/pipeline-rules.md`.
- regression: none, this change fixes no fault of the program.
