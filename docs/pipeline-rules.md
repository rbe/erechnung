# Pipeline rules

The shared part is the same in every repository. Change it everywhere or nowhere. This repository's facts go under "This repository" and "Divergences".

## Shared rules

The Makefile is the interface. A laptop and CI run the same targets, and a target does the same thing in both places. The workflow calls `make` and moves artifacts. It holds no other logic. Podman is the only container engine. The toolchain runs in a pinned image, so the host needs make, Podman, git, and gh.

`sdlc.mk` at the repository root is the shared makefile. It is byte-identical to the canonical copy. The project Makefile sets `IMAGE`, `PACKAGE`, and `KEEP_VERSIONS`, includes `sdlc.mk`, and defines the project targets.

There is one workflow, `.github/workflows/ci.yml`. Jobs, in order: `setup`, then `build`, `test`, and `docs` beside each other, then `publish-container` (needs `build` and `test`), then `report`. A repository that ships a release asset adds `publish-github`, which also needs `build` and `test`. Each job runs the make target with its name. `.github/workflows/publish-client.yml` publishes `@rbe/erechnung-client` and is not a job in that workflow.

`publish-*` runs on a push to the default branch and when `workflow_dispatch` selects it. A tag push does not start a run. Any other branch runs through `report` and does not publish. A manual publish runs `build` and `test` first. In-progress runs are cancelled only off the default branch.

The published version is the nearest `vMAJOR.MINOR.PATCH` tag, without the `v`, plus `-` and the GitHub run number. A default-branch publish also tags `latest`, then keeps that run and the next-lower run number on the same `MAJOR.MINOR.PATCH` line. A manual publish from any other ref tags the version only: it does not move `latest` and cleanup deletes nothing. There is no `edge`, `sha-*`, or bare version tag. No such tag, or a nearer pre-release tag, fails the publish. Cleanup does not delete a GHCR version that still carries `latest` or any tag other than `MAJOR.MINOR.PATCH-<run>`. A missing GHCR package (HTTP 404) is an empty list, so the first publish's cleanup does not fail the job. A skipped or failed publish deletes nothing.

Every upload sets `retention-days`: 1 for intermediates, 14 for `report` and rendered docs. `setup` starts with `cleanup-actions-artifacts`, which deletes this repository's other artifacts once they are an hour old. The current run's artifacts stay, and so do `report` and `docs`.

`report` is last. It still runs when an earlier job fails or is skipped. It writes `build/report/index.md`.

Packages and images contain the tested build only. `.containerignore` keeps out `.claude/`, `.cursor/`, `AGENTS.md`, `CLAUDE.md`, and `docs/`.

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
- Rule: pass the tested image between jobs when the image is the build output. Here: `publish-container` builds the image from the tested JAR in `build/dist`. Why: the `Containerfile` installs fonts and the entrypoint, and Gradle does not run in the image. The entrypoint runs `/opt/erechnung/erechnung` when that file is executable, and otherwise `java -jar /opt/erechnung/erechnung.jar`.
- Rule: the first runtime is the image the `Containerfile` builds. Here: that image is `docker.io/library/eclipse-temurin:25-jre`, not a GraalVM native binary. Why: `nativeCompile` needs a GraalVM JDK, a C toolchain, and reachability metadata for Mustang, Apache POI, and the PDF libraries. Toolchain detection stays off so a JAR build does not download GraalVM.
