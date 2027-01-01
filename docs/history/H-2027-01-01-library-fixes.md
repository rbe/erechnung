---
id: H-2027-01-01-library-fixes
title: Update js-yaml, ws, and minimatch to the fixed versions
adrs: []
skills: [r-component-upgrade, r-develop, r-review, r-release]
roadmap: []
proposals: []
---

# Update js-yaml, ws, and minimatch to the fixed versions

## Plan

The lock files take the versions that fix the open security alerts of GitHub. Out of scope: each library that these three do not need, and each range in `package.json`.

- size: normal, because the change updates dependencies.
- boundary: only the lock files change. The lint, the tests, and the generator of the contract types use them. The image holds none of them.

What the new versions change, read in their release notes and in the advisories:

- js-yaml 4.3.3 limits the length of a text that it builds from an array key (GHSA-2xrw-5p2q-h55j, high).
- @redocly/openapi-core 1.34.24 to 1.34.25 takes the new js-yaml and changes nothing else that the project uses.
- ws 8.23.4 and 8.23.2 fix four ways to stop a WebSocket server from outside. Two of them are open alerts here (GHSA-25qv-j4h4-x525 and GHSA-w7p6-25gg-jppr, high).
- minimatch 11.0.31 fixes patterns that take very long to compare (GHSA-p9q2-3w37-w9wr, medium, and GHSA-49wm-jrhm-7jr8 and GHSA-2mvf-44v5-7m6v, low). It needs brace-expansion 5.1.6 and @isaacs/nonrecursive-glob-match 1.1.14, so these two change too.

No release note names a change that breaks a caller. This change replaces #115, #117, and #118 of Dependabot.

## Develop

The lock files hold the new versions with the checksums of the npm registry. `npm ci` accepted them.
The version of the project stays, because nothing that it ships changes.

- Decided: nothing without the owner.

## Review

Gates: `make gates` passed in host mode.

A clean install of client/ and shared/ works, and the 7 tests of client/ pass.

An independent review compared each changed entry with the npm registry (version, address, checksum) and each dependent range. It found no fault in the lock files. It found inexact sentences in this text in some repositories of the task, and they are corrected.

security: the change removes known faults and adds no package, no listener, and no secret.
No other check applies, because no screen, no data, no route, and no message changes.

- plan: proven: js-yaml 4.3.3 and @redocly/openapi-core 1.34.25 in shared/package-lock.json, a clean `npm ci` and the tests named above passed.
- plan: proven: ws 8.23.4 in the root lock file, `make lint` and `make test` passed after `npm ci`.
- plan: proven: minimatch 11.0.31 in the root lock file, `make lint` and `make test` passed after `npm ci`.
- regression: none, this change fixes no fault of the project.
