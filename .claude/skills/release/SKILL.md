---
name: release
description: Use when changing the Makefile, `.github/workflows/ci.yml`, the container image, `publish-container`, `publish-github`, or the version.
---

# Release

`scripts/` holds the docs renderer and the container entrypoint. It may also hold release tagging, version bumps, and local integration tests. Version, cleanup, and the report are makefile targets. When optimizing the build, use build scans and the build cache.

DevOps configures the Git repository and GitHub Actions pipelines and owns release and version updates.

Before changing CI, publish, or the image, read `docs/pipeline-rules.md`. That file is the single copy of jobs, artifacts, branch rules, tags, tokens, Podman, and the GraalVM limit. Do not paste it into this skill.
