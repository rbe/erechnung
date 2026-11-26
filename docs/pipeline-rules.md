# Pipeline rules

The shared part is the same in every repository. Change it everywhere or nowhere. This repository's facts go under "This repository" and "Divergences". The Node 24 line is the Node template only. A Gradle project uses the JDK in its template. A project diverges by toolchain and writes that down.

## Shared rules

The Make contract is the r-project-setup skill. Make is the only interface. A person or an agent does the work through Make. `help` is the default goal. A target does the same thing on a laptop and in CI. The required targets are `setup`, `build`, `test`, `editorconfig`, `format`, `lint`, `integration`, and `coverage`. `test-changed` comes with the include. It is not a CI target. Set `TEST_CHANGED_CMD` before the include. Add `docs` only when this repository renders docs, and `login` when it publishes an image. `format` and `lint` run the one existing formatter and the one existing linter the language skill names. `coverage` writes `build/coverage/diff.md` for the lines this change touched. It does not apply a repository-wide percentage. Gradle, npm, Podman, python, and tar run inside those targets. CI runs those same targets.

The GitHub contract is the r-github-pipeline skill. Podman is the only container engine. The toolchain runs in a pinned image, so the host needs make, Podman, and git. The GitHub CLI runs in Podman, in the image of `make gh-image`. The Node template pins Node 24. A Gradle project uses the JDK in its template. A project diverges by toolchain and writes that down. The project Makefile sets `IMAGE`, `PACKAGE`, and `KEEP_VERSIONS`, includes `.claude/skills/r-github-pipeline/sdlc.mk` before any target, and defines the project targets. That include already provides `help`, so this repository leaves `project.mk` out. There is no root copy of `sdlc.mk`.

There is one workflow, `.github/workflows/ci.yml`. A step is a checkout, an artifact upload or download, or `run: make <target>`. Jobs, in order: `setup`, then `build` and `test` beside each other (and `docs`, only when the repository renders docs), then `publish-container` (needs `build` and `test`), then `report`. A repository that releases a JAR adds `publish-github`, which also needs `build` and `test`. Each job runs the make target with its name.

`publish-*` runs when `workflow_dispatch` selects it, and a human starts it. It runs on a push to the default branch only when the repository variable `AUTO_PUBLISH` is `true`. A tag push does not start a run. Any other branch runs through `report` and does not publish. A manual publish runs `build` and `test` first. In-progress runs are cancelled only off the default branch.

The published version is the nearest `vMAJOR.MINOR.PATCH` tag, without the `v`, plus `-` and the GitHub run number. A default-branch publish also tags `latest`, then keeps that run and the next-lower run number on the same `MAJOR.MINOR.PATCH` line. A manual publish from any other ref tags the version only: it does not move `latest` and cleanup deletes nothing. There is no `edge`, `sha-*`, or bare version tag. No such tag, or a nearer pre-release tag, fails the publish. Cleanup does not delete a GHCR version that still carries `latest` or any tag other than `MAJOR.MINOR.PATCH-<run>`. A missing GHCR package (HTTP 404) is an empty list, so the first publish's cleanup does not fail the job. A skipped or failed publish deletes nothing.

Every upload sets `retention-days`: 1 for intermediates, 14 for `report` and rendered docs. `setup` starts with `cleanup-actions-artifacts`, which deletes this repository's other artifacts once they are an hour old. The current run's artifacts stay, and so do `report` and `docs`.

`report` is last. It still runs when an earlier job fails or is skipped. It writes `build/report/index.md`.

Packages and images contain the tested build only: a binary or a container image. `.containerignore` keeps out `.claude/`, `CLAUDE.md`, `docs/`, and `data/`. Example data ships only from `examples/` when the path and the name say it is an example.

## This repository

| | |
| --- | --- |
| Image | `ghcr.io/rbe/erechnung` |
| Package | `rbe/erechnung` |
| Default branch | `master` |
| Toolchain | Gradle wrapper on the host JDK, Java 25. Runtime image `docker.io/library/eclipse-temurin:25-jre` |
| Release | `publish-github` attaches `build/dist/erechnung.jar` |

`make setup`, `make build`, and `make test` are the Gradle calls. The workflow checks out, uploads and downloads artifacts, and calls `make`. `make login` reads `REGISTRY_USER` and `REGISTRY_TOKEN` and runs `podman login ghcr.io`. `build` stages the shadow JAR at `build/dist/erechnung.jar`. `test` needs `setup`, so it runs beside `build`. The JAR Gradle writes remains `build/libs/erechnung-1.0.0.jar`. The workflow does not set `VERSION`, so the run number does not rename the JAR.

The version tag already on the default branch is `v1.0.0`. `make version` turns that tag and `GITHUB_RUN_NUMBER` into `1.0.0-<run>`. Publishing does not create a git tag and does not publish a release or image named `v1.0.0`.

`cleanup-actions-artifacts` is the first `make` step in `setup`, before any upload. It deletes this repository's artifacts that are at least an hour old, including leftover `gradle-user-home` and `build-output` artifacts. The job's `GITHUB_TOKEN` has `actions: write`.

## Divergences

Each entry names the shared rule, what differs, and why.

- Rule: the toolchain runs in a pinned image, and Gradle may add `setup-gradle` to the workflow. Here: `GRADLE=./gradlew` inside `make setup`, `make build`, and `make test`. The workflow has no Gradle step. The runner is `ubuntu-26.04`, whose default JDK is 25, and the Gradle toolchain selects Java 25. Why: a developer runs the same targets. The wrapper already produces the tested JAR. The runtime image stays Eclipse Temurin 25 JRE.
- Rule: the workflow may log in to the registry in its own run step. Here: `make login` reads `REGISTRY_USER` and `REGISTRY_TOKEN` and runs `podman login ghcr.io`. Why: the workflow only checks out, moves artifacts, and calls `make`.
- Rule: a repository that ships a release adds `publish-github`. Here: `publish-github` creates the `MAJOR.MINOR.PATCH-run` release and uploads the staged shadow JAR. Why: the product is delivered as that JAR and as the container image.
- Rule: the Java formatter is google-java-format. Here: Spotless runs google-java-format in its AOSP style, with a four-space indent. Why: the code already used a four-space indent, and the AOSP style keeps most lines unchanged.
- Rule: pass the tested image between jobs when the image is the build output. Here: `publish-container` builds the image from the tested JAR in `build/dist`. Why: the `Containerfile` installs fonts and the entrypoint, and Gradle does not run in the image. The entrypoint runs `/opt/erechnung/erechnung` when that file is executable, and otherwise `java -jar /opt/erechnung/erechnung.jar`.
- Rule: the first runtime is the image the `Containerfile` builds. Here: that image is `docker.io/library/eclipse-temurin:25-jre`, not a GraalVM native binary. Why: `nativeCompile` needs a GraalVM JDK, a C toolchain, and reachability metadata for Mustang, Apache POI, and the PDF libraries. Toolchain detection stays off so a JAR build does not download GraalVM.
