# E-Rechnung

E-Rechnung creates and checks ZUGFeRD and Factur-X invoices. The delivered build is the shadow JAR.

## Setup

Install JDK 25. In a checkout, `make` compiles the sources, runs the unit tests, and copies JUnit and JaCoCo output into `build/pipeline-report`. The Makefile calls the Gradle wrapper at `./gradlew` (Gradle 9.8.1). `make build` writes the runnable JAR `build/libs/erechnung-1.0.0.jar`. The workflow variable `VERSION` is `1.0.0`, and that value is the JAR version. `make docs` uses Python 3 and writes HTML under `build/docs`.

## Pipeline

The workflow file is `.github/workflows/ci.yml` (CI). Each job runs the Makefile target with the same name. An arrow means `needs`: the later job waits until the earlier one has finished. `docs` has no `needs` entry, so on a push it runs beside the chain. The pipeline rules are in [docs/pipeline-rules.md](docs/pipeline-rules.md).

```mermaid
flowchart LR
  setup --> build
  build --> test
  test --> report
  build --> publishGithub[publish-github]
  test --> publishGithub
  docs
```

- `setup` resolves the runtime and test classpaths and uploads the Gradle user home.
- `build` compiles the sources, writes the shadow JAR, and uploads that JAR. It needs `setup`. On a push it restores the Gradle cache from `setup`.
- `test` runs the unit tests and uploads JUnit and JaCoCo output when those files exist. It needs `build`. On a push it restores the cache and the build output.
- `docs` renders `docs/` to HTML and uploads `build/docs`. It starts on its own. That HTML stays out of the JAR.
- `report` copies the test output into `build/pipeline-report` and uploads it. It needs `test`, and it runs when `test` recorded files under `build/reports` or `build/test-results`. On a push it restores the test output.
- `publish-github` downloads the shadow JAR `build` already wrote and attaches it to a GitHub release. It needs `build` and `test`.

A push to `master` or `main` runs `setup`, `build`, `test`, and `docs`, runs `report` when `test` recorded report files, and runs `publish-github` after `build` and `test` succeed. That push publishes to the release named `v` plus `VERSION` and creates the release when it is missing. A push to any other branch runs through `report` and stops before publish.

`workflow_dispatch` (Run workflow) starts one job on the branch you choose: `setup`, `build`, `test`, `docs`, `report`, or `publish-github`. Choosing `publish-github` also runs `build` and `test`, then uploads the JAR from that build. That manual run is allowed to publish, and it uses the `release_tag` input. That release must already exist. A run that selects only `report` leaves `test` skipped, so `report` stays skipped.

`make publish-github` reads `RELEASE_TAG` and either `GH_TOKEN` or `GITHUB_TOKEN`, and it needs `gh` on `PATH`. It uploads the JAR already present in `build/libs`. `make package` writes that same JAR in a local checkout. The workflow jobs are `setup`, `build`, `test`, `docs`, `report`, and `publish-github`.

## Run

`java -jar build/libs/erechnung-1.0.0.jar --help` lists every command.
