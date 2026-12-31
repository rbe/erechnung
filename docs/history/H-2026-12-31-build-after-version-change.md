---
id: H-2026-12-31-build-after-version-change
title: make build passes after a change of the version
adrs: [ADR-0008]
skills: [r-plan, r-develop, r-review, r-record, r-jvm, r-shell]
roadmap: []
proposals: []
---

# make build passes after a change of the version

## Plan

After a change of the version, `make build` passes without `make clean`, and the image gets the JAR of the current version. Out of scope: the template of `r-github-pipeline`, which has the same recipe and belongs to RalfSkills.

The owner reported on 2026-12-31 that `make images` of OrgMe stops at erechnung with `_contract-build` Error 1 after a Gradle build without an error, and that `make clean build` passes.

Cause: `build/libs` keeps the JAR of each earlier version. The recipe searched that folder with a pattern and stopped, without a message, when it found more than one JAR. Reproduced: a build as 1.5.0 and then as 1.5.1 gives the same error.

- size: normal, because the change touches 4 files outside `docs/`.
- boundary: Gradle knows the version, so Gradle puts the JAR into `build/dist`. The Makefile only calls it, and the image reads only `build/dist`.
- security: no listener, no secret, no input.
- privacy: no personal data.
- ux-ui-design: no screen.
- api-design: no route.
- observability: the step that failed without a message is gone.
- performance: one copy of the JAR as before, and no `make clean`.

## Develop

`r-jvm`, `r-shell`. The new Gradle task `distJar` copies the output of `shadowJar` to `build/dist/erechnung.jar`. `assemble` and `test` depend on it. The recipe that searched `build/libs` and the variable `JAR_GLOB` are gone. `PackagingTest` and `LoggingJarTest` took the first JAR they found in `build/libs`, which could be an old one. They now read the JAR that the image takes.
Decided: nothing without the owner.
Declined: `make clean` before each build, because it costs more than a minute. Declined: a clear message for two JARs, because two JARs are no fault any more.
Missed check: `make images` was tested without erechnung, and no test built a second version in one folder.

## Review

All six gates passed in Podman. `integration` has no test in this project. 1 test is skipped, as before.
- security: no secret in the diff, no listener, no input.
- privacy: no personal data.
- ux-ui-design: no screen.
- api-design: no route.
- observability: the step that failed without a message is gone.
- performance: `make test` now also makes the copy of the JAR.
- method rule, names, pattern: kept.
- Finding, fixed: the `test` task did not declare the Makefile and the JAR as inputs, so Gradle could skip the new test.
- Finding, fixed: `README.md`, `docs/index.md`, and `docs/pipeline-rules.md` named `build/libs/erechnung-1.0.0.jar`, which does not exist.
- Left alone: the template of `r-github-pipeline` in RalfSkills has the old recipe.
- plan: proven: `make build` passes after a change of the version, by a build as 1.5.0, a build as 1.5.1, and then `make build` as 1.5.0 with both JARs in `build/libs`.
- plan: proven: the image gets the JAR of the current version, by `should_hold_current_version_when_jar_is_copied_to_dist`.
regression: `should_not_search_build_libs_when_makefile_builds_the_jar` failed on the old Makefile.
Not run: `make images` on a Mac with this change.
