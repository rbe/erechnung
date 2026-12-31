# Pipeline rules

The rules of the pipeline stand once, in the skills `r-project-setup` (the Make contract) and `r-github-pipeline` (the GitHub contract, the publish rules with `AUTO_PUBLISH`, versions, cleanup, and retention). This file does not repeat them. It holds only the facts of this repository and its divergences.

## This repository

| | |
| --- | --- |
| Image | `ghcr.io/rbe/erechnung` |
| Package | `rbe/erechnung` |
| Default branch | `master` |
| Host port | 8449, bound only by `make run` on `127.0.0.1`. The launcher of `make install` is a command-line tool and binds no port |
| Toolchain | Gradle 9.8.1 in Podman (`docker.io/library/gradle:9.8.1-jdk25`), Java 25; the host needs no JDK. Runtime image `docker.io/library/eclipse-temurin:25-jre` |

`make setup`, `make build`, and `make test` are the Gradle calls. The workflow checks out, uploads and downloads artifacts, and calls `make`. `make login` reads `REGISTRY_USER` and `REGISTRY_TOKEN` and runs `podman login ghcr.io`. `build` stages the shadow JAR at `build/dist/erechnung.jar`. `test` needs `setup`, so it runs beside `build`. The Gradle task `distJar` copies it there from `build/libs`, which also keeps the JARs of earlier versions. The workflow does not set `VERSION`, so the run number does not rename the JAR.

`TAG_VERSION_FILE` names `package.json`. After a merge to the default branch that raises the version there, the CI job `release-tag` creates the tag `vX.Y.Z`. The tag starts no workflow. `build.gradle.kts` and `shared/openapi.json` repeat the version, so a change raises all three files. `make version` turns the nearest tag and `GITHUB_RUN_NUMBER` into `X.Y.Z-<run>`. Publishing does not create a git tag and does not publish an image named `vX.Y.Z`.

`cleanup-actions-artifacts` is the first `make` step in `setup`, before any upload. It deletes the artifacts of every finished earlier run of this repository. The job's `GITHUB_TOKEN` has `actions: write`.

The runtime image is `docker.io/library/eclipse-temurin:25-jre`, not a GraalVM native binary. `nativeCompile` needs a GraalVM JDK, a C toolchain, and reachability metadata for Mustang, Apache POI, and the PDF libraries. Toolchain detection stays off, so a JAR build does not download GraalVM.

## Divergences

None.
