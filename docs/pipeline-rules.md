# Pipeline rules

E-Rechnung. One GitHub workflow, `.github/workflows/ci.yml` (CI). Each job calls the Makefile target with the same name. A job belongs here only when this repository produces that output.

## Jobs

The jobs, in workflow order:

- `setup`
- `build`
- `test`
- `docs`
- `report`
- `publish-github`

`publish-github` attaches the shadow JAR to a GitHub release. That is the publish job.

## Artifacts

Pass artifacts between jobs. Do not repeat a job's work in a later job. A job that can run once its own inputs exist runs beside the others.

`setup` resolves the runtime and test classpaths and uploads the Gradle user home.

`build` needs `setup`. On a push it restores that cache. It compiles the sources, writes the shadow JAR, and uploads the build output and that JAR.

`test` needs `build`. On a push it restores the cache and the build output. It runs the unit tests and uploads JUnit and JaCoCo output when those files exist.

`docs` has no `needs` entry. It renders `docs/` to HTML under `build/docs` and uploads that HTML. The HTML is not part of the JAR.

`report` needs `test`. It runs when `test` recorded files under `build/reports` or `build/test-results`. It restores that output and copies it into `build/pipeline-report`.

`publish-github` needs `build` and `test`. It downloads the shadow JAR `build` already wrote and attaches that file. A manual run of `publish-github` still runs `build` and `test`.

The shadow JAR contains the tested build only. `.gitignore` keeps out `.claude/`, `AGENTS.md`, `docs/`, and other instruction and private files, and the JAR task excludes those paths.

## Runs

A push to `master` or `main` runs `setup`, `build`, `test`, and `docs`, runs `report` when test artifacts exist, and runs `publish-github` after `build` and `test` succeed.

A push to any other branch runs through `report` and stops before publish.

`workflow_dispatch` starts one job on the chosen branch: `setup`, `build`, `test`, `docs`, `report`, or `publish-github`. Selecting `publish-github` also runs `build` and `test`, and that manual run may publish. Selecting only `report` leaves `test` skipped, so `report` stays skipped.

A default-branch push publishes to the release named `v` plus `VERSION` and creates that release when it is missing. A manual publish uses the `release_tag` input and requires that release to exist.

The workflow uses the latest major versions of GitHub Actions.

## Report and test

`test` writes a JaCoCo coverage report and JUnit output. `report` collects those artifacts and the job skips when none exist.

## Names

The workflow environment variable `VERSION` is the JAR version (`1.0.0`).
