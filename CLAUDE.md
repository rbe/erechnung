# E-Rechnung

E-Rechnung creates and checks ZUGFeRD and Factur-X invoices, from the command line and over a local HTTP API.

`CLAUDE.md` is the only entry file. The skills are under `.claude/skills/`.

Stages, in order: `r-plan`, `r-develop`, `r-review`, `r-release`. A new or vague request starts at `r-plan`. A request that names a source file, a failing test, or a roadmap defect starts at `r-develop`. Other skills: `r-record`, `r-project-report`, `r-project-setup`, `r-migrate-docs`, `r-github-pipeline`, `r-skills-review`, `r-component-upgrade`, `r-upgrade-java-components`, `r-upgrade-node-components`, `r-onboard`, `r-system-state-report` (say `state report`), `r-board-merge-report`, `r-board-merge`. Language skills: `r-jvm`, `r-node`, `r-shell`. Subskills `r-plan` asks and `r-review` checks: `r-security`, `r-api-design`, `r-observability`, `r-performance`, `r-privacy`, `r-ux-ui-design`. A project skill is an extra name listed here. There is no project skill.

This project ships as a container image and as a JAR in a GitHub release, with a manual publish.

The Java code is in `server/`, the HTTP contract is `shared/openapi.json`, and the TypeScript client is `client/`. The rules of this project are the ADRs in `docs/adr/`. The pipeline rules are in `docs/pipeline-rules.md`.

The general rules, the Agents section, and the communication contract stand once, in `rules.md` of `r-project-setup`. The next line imports that file. Do not copy it here.

@.claude/skills/r-project-setup/rules.md
