---
id: H-2027-01-01-odisee-image-name
title: The README says correctly where the image name of Odisee comes from
adrs: []
skills: [r-plan, r-develop, r-review, r-release, r-record]
roadmap: []
proposals: []
---

# The README says correctly where the image name of Odisee comes from

## Plan

The README said that Odisee takes the name of its image from the Git address of the checkout. Since version 3.0.0, the Makefile of Odisee sets the name itself. The sentence changes. Out of scope: everything else. The owner asked on 2027-01-01 to fix this text error.

- size: small, because one sentence of the README changes.

## Develop

One sentence of `README.md` changed. No language skill was needed.

## Review

All six gates passed on this machine with `TOOLS=host` after the last edit, and no test was skipped.

- security: no check applies, only a sentence changes.
- privacy: no personal data in the diff.
- ux-ui-design: no screen changes.
- api-design: no API changes.
- observability: no message changes.
- performance: no data path changes.
- r-reviewer: not run for one sentence. The fact was read in the Makefile of `rbe/odisee`, which has `NAME = odisee`.
- regression: none, no code was wrong.
- plan: proven: the sentence agrees with Odisee, `NAME = odisee` in the Makefile of `rbe/odisee` on `master`.
