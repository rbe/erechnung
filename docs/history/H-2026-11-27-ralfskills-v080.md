---
id: H-2026-11-27-ralfskills-v080
title: Move to RalfSkills v0.8.0
status: closed
adrs: []
skills: [r-plan, r-develop, r-review, r-jvm, r-github-pipeline]
roadmap: []
proposals: []
---

# Move to RalfSkills v0.8.0

## Plan

The owner asked for the move from v0.7.1 to commit 4c028a8, to be tagged v0.8.0. Declined: the own docs renderer, because requirement R-125 allows none.

## Develop

`apm.yml` pins the tag v0.8.0 and drops `r-upgrade-java-components` and `r-upgrade-node-components`. `CLAUDE.md` lists no upgrade skill. `scripts/render-docs.py`, `DocsRenderTest.java`, the renderer test in `PackagingTest.java`, and `DOCS_CMD` are deleted. `make docs` uses `render_docs.py`. `IMAGE_PREPARE` already stages the JAR for the multi-arch publish.

## Review

`PipelineWorkflowTest.java` stays. `make editorconfig`, `make format`, `make integration`, `make test`, `make coverage`, and `make check-docs` passed. `make lint` did not run: Gradle could not resolve `org.reflections:reflections:0.10.2` for Checkstyle in the cloud container.

## Release

Not invoked: the owner merges the pull request.
