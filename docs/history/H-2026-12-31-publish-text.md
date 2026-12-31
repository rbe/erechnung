---
id: H-2026-12-31-publish-text
title: The README says when CI publishes the image
adrs: []
skills: [r-plan, r-develop, r-review]
roadmap: []
proposals: []
---

# The README says when CI publishes the image

## Plan

The README and `docs/index.md` say the same about publishing: a push publishes nothing by default. Out of scope: the workflow and the other sections of the two files.

- size: small, because three lines of the README and one line of `docs/index.md` change.

## Develop

The README said that each push to `master` publishes the image. It now has the text of `docs/index.md` for the jobs `build` and `publish-container` and for a run by hand. Both files name the job `release-tag` and no longer name the old tag `v1.0.0`.

Decided: nothing without the owner.

## Review

- Gates: `make gates` passed in Podman in a cloud session. CI runs the same six targets.
- Checks (r-security r-privacy r-ux-ui-design r-api-design r-observability r-performance): only documentation changes.
- plan: proven: both files say the same about publishing, a comparison of the lines 27, 33, and 35 finds no difference.
- plan: proven: a push publishes nothing by default, the job `publish-container` of `.github/workflows/ci.yml` needs a start by hand or `AUTO_PUBLISH`.
- regression: none, this change fixes no fault of the program.
