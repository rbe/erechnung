# E-Rechnung

E-Rechnung creates and checks ZUGFeRD and Factur-X invoices, from the command line and over a local HTTP API.

This project ships as a container image, with a manual publish.

The Java code is in `server/`, the HTTP contract is `shared/openapi.json`, and the TypeScript client is `client/`. The rules of this project are the ADRs in `docs/adr/`. The pipeline rules are in `docs/pipeline-rules.md`.

@.claude/skills/r-project-setup/rules.md
