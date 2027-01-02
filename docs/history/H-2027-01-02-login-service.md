---
id: H-2027-01-02-login-service
title: The HTTP API asks for a sign-in
adrs: [ADR-0007, ADR-0010, ADR-2026-12-23-fj8]
skills: [r-plan, r-record, r-develop, r-jvm, r-shell, r-review, r-security, r-privacy, r-ux-ui-design, r-api-design, r-observability, r-performance]
roadmap: []
proposals: []
---

# The HTTP API asks for a sign-in

## Plan

The API of `make run` lets the login service `rbe/orgme-login` sign the browser in, when its image is on the machine. Out of scope: subsystem mode, where OrgMe asks with a token, and the command line.

- rule change: [ADR-0010](../adr/ADR-0010.md): "Own login service", 2027-01-01. Rule 10 names the login service, and rule 3 points to it.
- rule change: [ADR-0007](../adr/ADR-0007.md): "Own login service", 2027-01-01. The API can run without authentication, and it does not always do so.
- rule change: [ADR-2026-12-23-fj8](../adr/ADR-2026-12-23-fj8.md): "Own login service", 2027-01-01. `make run` starts the login service and takes a token file.
- size: large, because it changes who may call the API and adds a protocol.
- boundary: `LoginGate` decides who may pass, and only it asks `LoginService`. The routes know nothing of the sign-in.
- pattern: the gate of `rbe/reelbox`, in Java with the classes of the JDK.
- security: two new open routes, one secret read from a folder, one new outbound address on this machine. With the sign-in, the API also checks `Host` and `Origin`.
- privacy: no personal data. No token and no code in the log.
- ux-ui-design: one small page at `/` in German and English, because a sign-in must end on a page. The API has no other page.
- api-design: each route can answer `403` and `503`. `shared/openapi.json` says so. The pages of the sign-in are a named exception.
- observability: one line for each refused sign-in and for each silence of the service. The start line says whether the sign-in is on.
- performance: at most one question a minute for each token.
- plan review: `r-reviewer` reads the plan together with the code, see Review.

## Develop

- jvm: the language skill for the gate, the client of the service, and the tests.
- shell: `scripts/login-service.sh`, the same script as in `rbe/reelbox`.
- Decided: a program needs the token of `ORGME_TOKEN_FILE` when the login service is on the machine, so `make run` now takes that file. If wrong: a switch can turn the sign-in off.
- Decided: `make sign-in` prints a new link, as in the other apps. The sign-in is off on a host port other than 8449. If wrong: the login service needs the address of each port.

## Review

`r-reviewer` read the plan and the code, and found no request that reaches a route without a sign-in or the token. It had seven findings, one of them medium. All are fixed.

- security: about 75 forms of requests against the running container found no way past the gate and no way to another site. Fixed: a wrong token file stops `make run` before it replaces the running pod, and a token that is no text is refused.
- privacy: no personal data. No token, no code, and no query in the log.
- ux-ui-design: three small pages in German and English, each with one link. No finding.
- api-design: `shared/openapi.json` has `403` and `503`. Fixed: not at `GET /health`, which is always open. [ADR-0010](../adr/ADR-0010.md) rule 2 names the pages.
- observability: one line for each refused sign-in. Fixed, older than this change: a path with a line break could forge a line of the log.
- performance: Fixed (medium): a login service that hangs held each request for 5 seconds, one after the other. Now it holds one, and the next ones get `503` at once for 10 seconds.

Tested with the two images in a real browser: sign-in, sign-out, and a refused request a minute later. Not tested on a Mac. `make pod-test` did not run, because the image of Odisee is not in the cloud container.

Gates: `make gates` passed after the last edit.

- plan: proven: a browser signs in, and a request without a sign-in is refused, `LoginGateTest`.
- plan: proven: a program uses the token file, `LoginGateTest`. Subsystem mode has no sign-in, `SubsystemEnvironmentTest`.
- plan: proven: `make run` starts the login service only with its image and on port 8449, `LoginScriptTest`.
- regression: none, this change fixes no fault of the sign-in.
