---
id: H-2026-12-11-image-only-delivery
title: Deliver the container image only, without a GitHub release
status: started
adrs: [ADR-0008]
skills: [r-plan, r-develop, r-github-pipeline, r-jvm, r-record]
roadmap: []
proposals: []
---

# Deliver the container image only, without a GitHub release

## Plan

The owner decided on 2026-12-11: E-Rechnung delivers the container image only. RalfSkills rule R-202 says the same. The image keeps its build from the tested JAR in `build/dist`.

## Develop

Removed the Release blocks of `Makefile` and `.github/workflows/ci.yml`. Removed the `publish-github` job and its cleanup call. Updated `CLAUDE.md`, `README.md`, `docs/pipeline-rules.md`, and [ADR-0008](../adr/ADR-0008.md).

## Review

Not invoked yet.

## Release

Not invoked yet.
