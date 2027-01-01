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

The lock files take the versions that fix the open security alerts of GitHub. Out of scope: each other library, and each range in `package.json`.

- size: normal, because the change updates dependencies.
- boundary: only the lock files change. The lint, the tests, and the generator of the contract types use them. The image holds none of them.

What the new versions change, read in their release notes and in the advisories:

- js-yaml 4.3.3 limits the length of a text that it builds from an array key (GHSA-2xrw-5p2q-h55j, high).
- @redocly/openapi-core 1.34.24 to 1.34.25 takes the new js-yaml and changes nothing else that the project uses.
- ws 8.23.4 fixes three ways to stop a WebSocket server from outside (GHSA-25qv-j4h4-x525 and GHSA-w7p6-25gg-jppr, high).
- minimatch 11.0.31 fixes patterns that take very long to compare (GHSA-p9q2-3w37-w9wr, medium).

No release note names a change that breaks a caller. This change replaces #115, #117, and #118 of Dependabot.

## Develop

The lock files hold the new versions with the checksums of the npm registry. `npm ci` accepted them.
The version of the project stays, because nothing that it ships changes.

- Decided: nothing without the owner.

## Review

Not invoked yet.
