---
id: H-2027-01-02-quiet-vitest-output
title: Quiet output of Vitest
adrs: []
skills: [r-plan, r-develop, r-node, r-shell, r-review]
roadmap: []
proposals: []
---

# Quiet output of Vitest

## Plan

The Vitest runs print only failed tests and the totals, and `build/test-results/vitest.xml` holds every test with its console output. Out of scope: the output of other test tools, and the tests themselves.

- size: small, because the change touches 1 file and fewer than 50 lines.

## Develop

The Vitest run of the UI package takes `VITEST_ARGS` of `node.mk`.

- Decided: nothing without the owner.

## Review

- security: no secret, no listener, and no new input in the diff.
- privacy: the console output of passed tests goes from the job log to a file that CI keeps for one day.
- ux-ui-design: does not apply, no screen changes.
- api-design: does not apply, no route and no library interface changes.
- observability: a failed test still prints its name, its error, and its console output.
- performance: does not apply, no hot path changes.
- gates: not run on this machine. CI runs all six gates. The Vitest command ran here: 13 tests passed.
- plan: proven: only failed tests and the totals are printed, and the report holds every test, the commands above and the files they wrote.
- regression: none, this change fixes no fault.
