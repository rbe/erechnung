# Pipeline rules

E-Rechnung. The application pipeline is one GitHub workflow, `.github/workflows/ci.yml` (CI). Each job calls the Makefile target with the same name. A job belongs here only when this repository produces that output. The TypeScript client is published by `.github/workflows/publish-client.yml`, which is not a job in this pipeline.

## Jobs

The jobs, in workflow order:

- `setup`
- `build`
- `test`
- `docs`
- `publish-container`
- `publish-github`
- `report`

`publish-container` pushes `ghcr.io/rbe/erechnung`. `publish-github` attaches the shadow JAR to a GitHub release. The application pipeline does not publish to npm. `report` is last so it can include both publish results. It still runs when a publish job is skipped.

## Artifacts

Pass artifacts between jobs. Do not repeat a job's work in a later job. A job that can run once its own inputs exist runs beside the others.

`setup` resolves the runtime and test classpaths and uploads the Gradle user home.

`build` needs `setup`. On a push it restores that cache. It compiles the sources, writes the shadow JAR, and uploads the build output and that JAR.

`test` needs `build`. On a push it restores the cache and the build output. It runs the unit tests and uploads JUnit and JaCoCo output when those files exist.

`docs` has no `needs` entry. It renders `docs/` to HTML under `build/docs` and uploads that HTML. The HTML is not part of the JAR or the image.

`publish-container` needs `build` and `test`. It downloads the shadow JAR `build` already wrote, builds the image with Podman from one `Containerfile`, and pushes it. It does not run Gradle. A manual run of `publish-container` still runs `build` and `test`. After that push succeeds, the same job runs `make cleanup-container-versions`.

`publish-github` needs `build` and `test`. It downloads the shadow JAR `build` already wrote and attaches that file. A manual run of `publish-github` still runs `build` and `test`. After that publish succeeds, the same job runs `make cleanup-github-releases`.

`report` needs `setup`, `build`, `test`, `docs`, `publish-container`, and `publish-github`. It downloads whatever those jobs uploaded and writes `build/pipeline-report`. The artifact's `index.html` is the single report: run metadata, job results, make output, Gradle output, test results, coverage, the shadow JAR (name, size, checksum, Main-Class), the container build (runtime, tags, image id, digest), and publish results. Rendered HTML docs stay in the separate `docs` artifact.

The shadow JAR and the image contain the tested build only. `.gitignore` and `.containerignore` keep out `.claude/`, `AGENTS.md`, `docs/`, and other instruction and private files, and the JAR task excludes those paths. The image build context is a staged directory that holds the tested JAR and the entrypoint.

## Runs

A push to `master` or `main` runs `setup`, `build`, `test`, and `docs`, runs `publish-container` and `publish-github` after `build` and `test` succeed, and then runs `report`.

A push to any other branch skips `publish-container` and `publish-github`. `report` still runs.

`workflow_dispatch` starts one job on the chosen branch: `setup`, `build`, `test`, `docs`, `publish-container`, `publish-github`, or `report`. Selecting `publish-container` or `publish-github` also runs `build` and `test`, and that manual run may publish. `report` runs after either publish selection. Selecting only `report` leaves `test` skipped, so `report` stays skipped.

A default-branch push publishes the image and the GitHub release. A manual publish uses the same version. Both fail when the commit has no reachable `vMAJOR.MINOR.PATCH` tag, rather than inventing one.

The workflow uses the latest major versions of GitHub Actions.

## Report and test

`test` writes a JaCoCo coverage report and JUnit output. `report` collects those artifacts, plus make logs, Gradle logs, the shadow JAR, container metadata, and release results. The report job runs on a push even when a publish job is skipped and even when `test` fails, as long as the workflow was not cancelled.

## Names

The workflow environment variable `VERSION` is the Gradle JAR version (`1.0.0`). It is not the published image tag.

The workflow environment variable `IMAGE` is `ghcr.io/rbe/erechnung`.

The published image tag and the GitHub release name are `MAJOR.MINOR.PATCH-RUN`. `MAJOR.MINOR.PATCH` is the nearest git tag `vMAJOR.MINOR.PATCH` reachable from the commit, with the leading `v` removed. `RUN` is `GITHUB_RUN_NUMBER`, the unique number of that GitHub Actions run. A tag `v1.0.0` and run `42` publish `1.0.0-42`. The same image is also tagged `latest`. `latest` moves to that image and is not a separate package version. The publish does not add a `sha-*` tag and does not publish the bare `v*` tag as a second version.

## Cleanup

`make cleanup-container-versions` runs in the `publish-container` job after `make publish-container` succeeds. It keeps the package version just pushed and exactly one former package version of `ghcr.io/rbe/erechnung`, and deletes every older package version. The former is the newest package version older than the one just pushed. `latest` is a tag on the current version, so it is not a third version.

`make cleanup-github-releases` runs in the `publish-github` job after `make publish-github` succeeds. It keeps the release just published and exactly one former release, and deletes every older release. The `v*` git tag that supplied the version number is not deleted.

When only one image version or one release exists, that cleanup deletes nothing. A skipped or failed publish job does not run its cleanup, so it deletes nothing. Cleanup uses the token already used to publish. The workflow does not add a cleanup job. `report` stays last.

## Image runtime

The image is Eclipse Temurin 25 JRE (`docker.io/library/eclipse-temurin:25-jre`) running the tested shadow JAR. Podman is the container engine. There is one `Containerfile`.

A GraalVM native image is not this step. The Gradle Native Image plugin is present with toolchain detection turned off, so `make build` stays on the Temurin JDK. `nativeCompile` would add a GraalVM JDK and a C toolchain, and the invoice stack (Mustang, Apache POI, and the PDF libraries) needs reachability metadata this build does not have. The entrypoint execs `/opt/erechnung/erechnung` when that file is executable, which is where a later native binary goes. Until then it runs `java -jar /opt/erechnung/erechnung.jar`.
