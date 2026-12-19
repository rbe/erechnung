# Pipeline rules

The rules of the pipeline stand once, in the skills `r-project-setup` (the Make contract) and `r-github-pipeline` (the GitHub contract, the publish rules with `AUTO_PUBLISH`, versions, cleanup, and retention). This file does not repeat them. It holds only the facts of this repository and its divergences.

## This repository

| | |
| --- | --- |
| Image | `ghcr.io/rbe/erechnung` |
| Package | `rbe/erechnung` |
| Default branch | `master` |
| Toolchain | Gradle 9.8.1 in Podman (`docker.io/library/gradle:9.8.1-jdk25`), Java 25; the host needs no JDK. Runtime image `docker.io/library/eclipse-temurin:25-jre` |

`make setup`, `make build`, and `make test` are the Gradle calls. The workflow checks out, uploads and downloads artifacts, and calls `make`. `make login` reads `REGISTRY_USER` and `REGISTRY_TOKEN` and runs `podman login ghcr.io`. `build` stages the shadow JAR at `build/dist/erechnung.jar`. `test` needs `setup`, so it runs beside `build`. The JAR Gradle writes remains `build/libs/erechnung-1.0.0.jar`. The workflow does not set `VERSION`, so the run number does not rename the JAR.

The version tag already on the default branch is `v1.0.0`. `make version` turns that tag and `GITHUB_RUN_NUMBER` into `1.0.0-<run>`. Publishing does not create a git tag and does not publish an image named `v1.0.0`.

`cleanup-actions-artifacts` is the first `make` step in `setup`, before any upload. It deletes this repository's artifacts that are at least an hour old, including leftover `gradle-user-home` and `build-output` artifacts. The job's `GITHUB_TOKEN` has `actions: write`.

## Divergences

Each entry names the shared rule, what differs, and why.

- Rule: the Java formatter is google-java-format. Here: Spotless runs google-java-format in its AOSP style, with a four-space indent. Why: the code already used a four-space indent, and the AOSP style keeps most lines unchanged.
- Rule: `PORT` is 8443 inside an https image, and `make run` and the launcher bind `HOST_PORT` (R-115 of RalfSkills). Here: `PORT` is 8449 and `HOST_PORT` is empty. Why: the image is a command-line tool, so the launcher publishes no port. `--serve` listens on 8449 inside and outside the container, so the server URL in `shared/openapi.json` stays `https://127.0.0.1:8449`.
- Rule: the first runtime is the image the `Containerfile` builds. Here: that image is `docker.io/library/eclipse-temurin:25-jre`, not a GraalVM native binary. Why: `nativeCompile` needs a GraalVM JDK, a C toolchain, and reachability metadata for Mustang, Apache POI, and the PDF libraries. Toolchain detection stays off so a JAR build does not download GraalVM.
