# E-Rechnung

E-Rechnung creates and checks ZUGFeRD and Factur-X invoices. The delivered build is the shadow JAR and the container image `ghcr.io/rbe/erechnung`.

## Setup

Install JDK 25. In a checkout, `make` compiles the sources, runs the unit tests, and writes `build/pipeline-report`. The Makefile calls the Gradle wrapper at `./gradlew` (Gradle 9.8.1). `make build` writes the runnable JAR `build/libs/erechnung-1.0.0.jar`. The workflow variables are `VERSION` (`1.0.0`) and `IMAGE` (`ghcr.io/rbe/erechnung`). `VERSION` is the Gradle JAR version. The published image tag and GitHub release use the nearest git tag, such as `v1.0.0`, with the leading `v` removed, plus the GitHub run number, such as `1.0.0-42`. `make docs` uses Python 3 and writes HTML under `build/docs`.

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
- `publish-container` downloads the shadow JAR `build` already wrote, builds `ghcr.io/rbe/erechnung` with Podman, and pushes it. It needs `build` and `test`. It does not run Gradle. After the push succeeds it keeps that image version and one former version.
- `publish-github` downloads that same JAR and attaches it to a GitHub release. It needs `build` and `test`. After the upload succeeds it keeps that release and one former release.
- `report` is last. It downloads the logs, test output, coverage, shadow JAR, container build, and publish results from the jobs that ran, and uploads one `report` artifact. Open `index.html` in that artifact. It needs every earlier job, and it still runs when a publish job is skipped or failed.

A push to `master` or `main` runs `setup`, `build`, `test`, and `docs`, runs both publish jobs after `build` and `test` succeed, and then runs `report`. That push publishes the image and the GitHub release as `MAJOR.MINOR.PATCH-RUN`. The numbers come from the nearest `vMAJOR.MINOR.PATCH` tag, without the `v`, and the GitHub run number. The newest image is also tagged `latest`. There is no commit-sha tag and no second `v*` release. If that `v*` tag is missing, publish fails. A push to any other branch skips both publish jobs and still runs `report`. The application pipeline does not publish to npm.

`workflow_dispatch` (Run workflow) starts one job on the branch you choose: `setup`, `build`, `test`, `docs`, `publish-container`, `publish-github`, or `report`. Choosing `publish-container` or `publish-github` also runs `build` and `test`, then that publish job, then `report`. That manual run is allowed to publish, and it uses the same `MAJOR.MINOR.PATCH-RUN` name. A published image is also tagged `latest`. A run that selects only `report` leaves `test` skipped, so `report` stays skipped.

After `make publish-container` succeeds, `make cleanup-container-versions` keeps the image version just pushed and one former version, and deletes every older package version. After `make publish-github` succeeds, `make cleanup-github-releases` keeps the release just published and one former release, and deletes every older release. One existing version or release is left alone. A skipped or failed publish does not delete anything. `make publish-github` needs `gh` on `PATH` and either `GH_TOKEN` or `GITHUB_TOKEN`. `make publish-container` reads `IMAGE` and either token, and it needs Podman on `PATH`. Neither command prints the token. `make package` writes the same JAR in a local checkout.

## Run

`java -jar build/libs/erechnung-1.0.0.jar --help` lists every command.

The container runs that same JAR on Eclipse Temurin 25 JRE (`docker.io/library/eclipse-temurin:25-jre`). A bare run prints help and exits. Mount the working directory at `/data`:

```bash
podman run --rm -v "$PWD:/data" ghcr.io/rbe/erechnung:latest --help
```

The Writer-template command needs LibreOffice, which is not in the image. Build a local image with `make build` and then `make image`.

## HTTP API

The jar can serve the same five operations over HTTP. There is no authentication. It binds to `127.0.0.1:8080` unless you pass `--host` or `--port`. The contract is `shared/openapi.json`. Callers send JSON and pass filesystem paths on this machine.

```bash
java -jar build/libs/erechnung-1.0.0.jar --serve
```

`POST /invoices` creates a ZUGFeRD PDF (`-p`). `POST /invoices/extract` extracts XML (`-x`). `POST /invoices/check` checks PDF/A-3 and EN 16931 (`-k`). `POST /invoices/pdfa` converts to PDF/A-3B (`-a`). `POST /invoices/from-template` fills a Writer template (`-w`).

## TypeScript client

`client/` is the package `@rbe/erechnung-client`. It is not published by the application pipeline. `.github/workflows/publish-client.yml` packs it, creates a GitHub Release, and publishes it to GitHub Packages on a `client-v*` tag (or when that workflow creates the tag). After the `client-v0.1.0` release, another repository depends on it with:

```
@rbe:registry=https://npm.pkg.github.com
```

```json
{
  "@rbe/erechnung-client": "0.1.0"
}
```
