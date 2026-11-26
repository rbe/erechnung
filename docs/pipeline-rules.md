# Pipeline rules

The rules of the pipeline stand once, in the skills `r-project-setup` (the Make contract) and `r-github-pipeline` (the GitHub contract, the publish rules with `AUTO_PUBLISH`, versions, cleanup, and retention). This file does not repeat them. It holds only the facts of this repository and its divergences.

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
