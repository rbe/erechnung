# E-Rechnung

E-Rechnung creates and checks ZUGFeRD and Factur-X invoices. The delivered build is the shadow JAR and the container image `ghcr.io/rbe/erechnung`.

## Setup

Install JDK 25. In a checkout, `make` compiles the sources, runs the unit tests, and writes `build/pipeline-report`. The Makefile calls the Gradle wrapper at `./gradlew` (Gradle 9.8.1). `make build` writes the runnable JAR `build/libs/erechnung-1.0.0.jar`. The workflow variables are `VERSION` (`1.0.0`) and `IMAGE` (`ghcr.io/rbe/erechnung`). `VERSION` is the JAR version and the image tag. `make docs` uses Python 3 and writes HTML under `build/docs`.

`make image` needs Podman. It builds the image from the JAR already in `build/libs` and does not push. `make publish-container` builds that same image and pushes it.

## Pipeline

The workflow file is `.github/workflows/ci.yml` (CI). Each job runs the Makefile target with the same name. An arrow means `needs`: the later job waits until the earlier one has finished. `docs` has no `needs` entry, so on a push it runs beside the chain. `report` waits for `docs` and for both publish jobs. The pipeline rules are in [docs/pipeline-rules.md](docs/pipeline-rules.md).

```mermaid
flowchart LR
  setup --> build
  build --> test
  build --> publishContainer[publish-container]
  test --> publishContainer
  build --> publishGithub[publish-github]
  test --> publishGithub
  publishContainer --> report
  publishGithub --> report
  docs --> report
```

- `setup` resolves the runtime and test classpaths and uploads the Gradle user home.
- `build` compiles the sources, writes the shadow JAR, and uploads that JAR. It needs `setup`. On a push it restores the Gradle cache from `setup`.
- `test` runs the unit tests and uploads JUnit and JaCoCo output when those files exist. It needs `build`. On a push it restores the cache and the build output.
- `docs` renders `docs/` to HTML and uploads `build/docs`. It starts on its own. That HTML stays out of the JAR and the image.
- `publish-container` downloads the shadow JAR `build` already wrote, builds `ghcr.io/rbe/erechnung` with Podman, and pushes it. It needs `build` and `test`. It does not run Gradle.
- `publish-github` downloads that same JAR and attaches it to a GitHub release. It needs `build` and `test`.
- `report` is last. It downloads the logs, test output, coverage, shadow JAR, container build, and publish results from the jobs that ran, and uploads one `report` artifact. Open `index.html` in that artifact. It needs every earlier job, and it still runs when a publish job is skipped or failed.

A push to `master` or `main` runs `setup`, `build`, `test`, and `docs`, runs both publish jobs after `build` and `test` succeed, and then runs `report`. That push publishes the image and publishes to the GitHub release named `v` plus `VERSION`, creating the release when it is missing. The image is tagged `$VERSION`, `latest`, and `sha-` plus the first 12 characters of the commit. A push to any other branch skips both publish jobs and still runs `report`. This repository does not publish to npm.

`workflow_dispatch` (Run workflow) starts one job on the branch you choose: `setup`, `build`, `test`, `docs`, `publish-container`, `publish-github`, or `report`. Choosing `publish-container` or `publish-github` also runs `build` and `test`, then that publish job, then `report`. That manual run is allowed to publish. A manual `publish-github` uses the `release_tag` input, and that release must already exist. A manual `publish-container` pushes `$VERSION` and the commit tag. It also pushes `latest` when the selected branch is `master` or `main`. A run that selects only `report` leaves `test` skipped, so `report` stays skipped.

`make publish-github` reads `RELEASE_TAG` and either `GH_TOKEN` or `GITHUB_TOKEN`, and it needs `gh` on `PATH`. `make publish-container` reads `IMAGE`, `VERSION`, and either token, and it needs Podman on `PATH`. Neither command prints the token. `make package` writes the same JAR in a local checkout.

## Run

`java -jar build/libs/erechnung-1.0.0.jar --help` lists every command.

The container runs that same JAR on Eclipse Temurin 25 JRE (`docker.io/library/eclipse-temurin:25-jre`). A bare run prints help and exits. Mount the working directory at `/data`:

```bash
podman run --rm -v "$PWD:/data" ghcr.io/rbe/erechnung:1.0.0 --help
```

The Writer-template command needs LibreOffice, which is not in the image. Build a local image with `make build` and then `make image`.
