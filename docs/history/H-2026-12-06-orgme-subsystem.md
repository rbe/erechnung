---
id: H-2026-12-06-orgme-subsystem
title: E-Rechnung as an OrgMe subsystem
status: started
adrs: [ADR-0010]
skills: [r-plan, r-develop, r-jvm, r-node, r-shell, r-security, r-privacy, r-ux-ui-design, r-api-design, r-observability, r-performance]
roadmap: [W-3]
proposals: [P-3]
---

# E-Rechnung as an OrgMe subsystem

## Plan

The slice starts from proposal [P-3](../proposals/P-3.md), which holds the questions, the answers of the owner of 2026-12-06, and the lines of the six check skills. The owner asked on 2026-12-06 to build it now. [ADR-0010](../adr/ADR-0010.md) states the rules that the tests prove.

Boundary and pattern: E-Rechnung owns every file in its data folder, and only its HTTP server reads or writes them. The UI package only shows what the server sends and calls the API at `apiBase`. OrgMe forwards the requests with the token and never reads the data folder (ADR-0025 decision 4 of `rbe/finanzdesk`).

## Develop

The server got `GET /health`, the token file, the subsystem mode with the data folder and port 8082, the file routes, and the error body `{ "error" }` ([ADR-0010](../adr/ADR-0010.md) rules 1 to 6). New classes in `application/http`: `TokenFile`, `BearerToken`, `DataFolder`, `FileRoutes`, `Replies`, `RequestFailure`, `BuildVersion`, and in `application`: `SubsystemEnvironment`. `Configuration.useDataFolder` reads `erechnung.properties` of the data folder. `OpenApiValidator` and `shared/src/validate.mjs` accept the schema type `array`. The entry point of the image runs `--serve` in the pod. `client/` reads `error` instead of `message` and has version 0.2.0. The JAR has version 1.1.0.

The UI package `erechnung/ui` ([ADR-0010](../adr/ADR-0010.md) rule 7) is new: `package.json` at the top, `ui/src/` with `FilesPage`, the texts in German and English, and Vitest tests. A Sonnet agent wrote it from a brief, and the orchestrator ran its checks again.

The Makefile runs the UI tests in `make test`, ESLint and `tsc` in `make lint`, Prettier in `make format`, and the new target `make contract-check`. `make setup` packs `node_modules` into `build/deps/`, and `ci.yml` got the Deps blocks of the template, so the test job unpacks it. `ContainerImageTest` checked that the whole Makefile names no `npm`. It now checks that `IMAGE_PREPARE` names no `npm`, because the Makefile runs npm for the UI package and the image still builds from the JAR only.

Language skills: `r-jvm` for the Java files, `r-node` for the UI package and `shared/` and `client/`, `r-shell` for the entry point and the Makefile. Tests: `SubsystemModeTest` (10), `TokenFileTest` (3), `SubsystemEnvironmentTest` (3), `ContainerEntrypointTest` (3), 2 new tests in `shared/test/contract.test.mjs`, and 11 Vitest tests, each with `id: ADR-0010`. `npm test` in `shared/` (5 tests) and `client/` (5 tests) passed. No make target runs them, as before this slice. The diff coverage of the Java change is 78 % (`build/coverage/diff.md`). `Main.serve` is not covered, because it blocks until the process stops. `r-review` runs the gates.

## Review

`make gates` passed with `TOOLS=host` in a cloud session without Podman: `make editorconfig`, `make format`, `make lint`, `make test` (184 JUnit tests and 11 Vitest tests), `make integration` (no entry), and `make coverage`. `make contract-check` passed. Its output says "contract version 1"; that text comes from `rbe/orgme-contract` v0.2.0, whose rules are contract version 2. No image was built and no pod ran, because the session has no Podman.

- security: the listener stays on loopback; with `ORGME_TOKEN_FILE` every route needs the bearer token, compared in constant time; the token file is created with mode 0600, refused when open to other users, and never reachable by a file route; a file name with `..`, `\`, a control character, or a leading `.` gets 400, and a resolved path must stay inside the real path of the data folder; an upload stops at 25 MB with 413.
- privacy: invoices stay in the data folder; no log line holds a file content, a buyer field, or the token; a 500 answer has a fixed text.
- ux-ui-design: the page has a loading text, an empty state with the upload control, an error state with the server text and a control that loads again, the check result as text, and a German and English switch with `aria-pressed`.
- api-design: `GET /health` 200; `GET /files` 200; `GET /files/{name}` 200 or 404; `PUT /files/{name}` 201 for a new file and 200 for a replaced one; 400, 401, 404, 413, and 500 have `{ "error" }`; `shared/openapi.json`, `shared/src/generated.ts`, and `client/` changed with the handler; one handler in `InvoiceHttpServer.handle` turns each error into an answer.
- observability: `--serve` logs the address, the data folder, and whether a token is on, never the token; a rejected request logs a warning, and an unexpected failure logs its cause through SLF4J.
- performance: the largest input is one upload of 25 MB, streamed to a temporary file in 64 KB blocks; the list walks the data folder once per request.

No finding is open.

## Release

Not invoked yet.
