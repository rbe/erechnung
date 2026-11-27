---
id: H-2026-11-27-gradle-in-podman
title: Gradle runs in Podman, the host needs no JDK
status: closed
adrs: []
skills: [r-develop, r-review, r-jvm, r-github-pipeline]
roadmap: []
proposals: []
---

# Gradle runs in Podman, the host needs no JDK

## Plan

The owner asked to remove the divergence "Gradle wrapper on the host JDK". The general rules say Make runs every tool in Podman.

## Develop

`GRADLE` runs `gradle` in `docker.io/library/gradle:9.8.1-jdk25` through `GRADLE_RUN`. `docs/pipeline-rules.md`, `README.md` and `docs/index.md` drop the host JDK. `ShadowJarPathTest` and `PipelineReportTest` call the inner `make` with `GRADLE=./gradlew`. `ContainerImageTest` checks the Podman Gradle image.

## Review

Passed in a cloud container with Docker behind a `podman` shim: `make setup`, `format`, `lint`, `test` (182 tests), `editorconfig`, `links-check`, and `build`. Maven Central answered HTTP 429 on some runs, and a later run passed.

## Release

One pull request on `claude/project-thread-hbconl`.
