# E-Rechnung

E-Rechnung creates and checks ZUGFeRD and Factur-X invoices. The delivered build is the shadow JAR and the container image `ghcr.io/rbe/erechnung`.

## Setup

The host needs Make, Git, and Podman. Gradle runs in Podman in the image `docker.io/library/gradle:9.8.1-jdk25`. In a checkout, `make` lists the targets. `make ci` resolves dependencies, compiles the sources, checks EditorConfig, the format, and the lint rules, runs the unit tests and the coverage of the change, renders the docs, and writes `build/report/index.md`. It does not publish. The Makefile runs Gradle 9.8.1, the version of the wrapper, in that image. `make build` writes the runnable JAR `build/dist/erechnung.jar`. The version of the JAR stands in `build.gradle.kts`. The published image tag uses the nearest git tag, `v1.0.0`, with the leading `v` removed, plus the GitHub run number, such as `1.0.0-42`. `make docs` runs Python in Podman and writes HTML under `build/docs`.

`make image` needs Podman. It builds the image from the JAR in `build/dist` and does not push. `make publish-container` builds that same image and pushes it.

## Pipeline

The workflow file is `.github/workflows/ci.yml` (CI). Each job runs the Makefile target with the same name. An arrow means `needs`. `build`, `test`, and `docs` need `setup` and run beside each other. `report` waits for every earlier job. The pipeline rules are in [pipeline-rules.md](pipeline-rules.md).

```mermaid
flowchart LR
  setup --> build
  setup --> test
  setup --> docs
  build --> publishContainer[publish-container]
  test --> publishContainer
  publishContainer --> report
  docs --> report
```

- `setup` deletes this repository's Actions artifacts of every finished earlier run, then resolves the runtime and test classpaths. `make setup`, `make build`, and `make test` are the Gradle calls.
- `build` compiles the sources and writes the shadow JAR. In a run that publishes, it uploads `build/dist`. It needs `setup`.
- `test` runs the unit tests and uploads JUnit and JaCoCo output. It needs `setup`, so it runs beside `build` and compiles from the Gradle cache.
- `docs` renders `docs/` to HTML and uploads `build/docs`. It needs `setup`. That HTML stays out of the JAR and the image.
- `publish-container` downloads the JAR `build` already wrote, logs in with `make login`, builds `ghcr.io/rbe/erechnung` with Podman, and pushes the version, plus `latest` on the default branch. It needs `build` and `test`. It does not run Gradle. After a default-branch push it keeps that run and the next-lower run on that line.
- `report` is last. It collects logs and summaries and uploads one `report` artifact. Open `index.md` in that artifact. It still runs when an earlier job is skipped or failed.

A push to `main` or to any other branch runs `setup`, `build`, `test`, and `docs`, and then `report`. By default it publishes nothing. `publish-container` runs only when a person starts it, or on a push to `main` when the repository variable `AUTO_PUBLISH` is `true`. The image gets the tag `MAJOR.MINOR.PATCH-run`. The numbers come from the nearest `vMAJOR.MINOR.PATCH` tag, without the `v`, and the GitHub run number. On `main` the image is also tagged `latest`. There is no commit-sha tag. Publishing creates no git tag and no GitHub release. The job `release-tag` creates the tag after a merge to `main` that raises the version. If that `v*` tag is missing, or a nearer pre-release tag is closer, publish fails. A tag push does not start a run. The application pipeline does not publish to npm. `.github/workflows/publish-client.yml` publishes the TypeScript client and is not part of this pipeline.

`workflow_dispatch` (Run workflow) starts the selected job and the jobs it needs: `setup`, `build`, `test`, `docs`, `publish-container`, `report`, or `skills-update`. Choosing `publish-container` also runs `setup`, `build`, and `test` first, and `report` last. On the default branch the image is also tagged `latest`. From any other ref the image is tagged with the version only, and cleanup deletes nothing.

After `make publish-container` succeeds on the default branch, `make cleanup-container-versions` keeps that run and the next-lower run number on the same `MAJOR.MINOR.PATCH` line. It leaves a version that still has `latest` or any tag other than `MAJOR.MINOR.PATCH-<run>`. A missing GHCR package is an empty list. Off the default branch the cleanup deletes nothing. A skipped or failed publish does not delete anything. `make publish-container` reads `IMAGE` and needs Podman on `PATH`. It does not print the token. Intermediates expire after one day. `report` and the rendered docs expire after 14 days.

## Run

`java -jar build/dist/erechnung.jar --help` lists every command.

The container runs that same JAR on Eclipse Temurin 25 JRE (`docker.io/library/eclipse-temurin:25-jre`). Its image command is `--help`, so `podman run` with no extra arguments prints help and exits 0. A bare `java -jar` run does not print help: it writes `No operation selected. Run with --help.` to the error stream and exits with code 2. Mount the working directory at `/data`:

```bash
podman run --rm -v "$PWD:/data" ghcr.io/rbe/erechnung:latest --help
```

The Writer-template command needs LibreOffice, which is not in the image. The HTTP API of `make run` uses Odisee instead. Build a local image with `make build` and then `make image`.

## HTTP API

The jar can serve the same five operations over HTTPS. Without `ORGME_TOKEN_FILE` and without the login service there is no authentication. It binds to `127.0.0.1:8449` unless you pass `--host` or `--port`. No other project uses port 8449. Host ports 8080 and 8443 stay free for other projects. The contract is `shared/openapi.json`. Callers send JSON and pass filesystem paths on the machine or in the container that runs the server. The server listens with HTTPS only. It reads the certificate `tls/cert.pem` and the key `tls/key.pem` from the working directory. The image entry point writes a new self-signed certificate for `127.0.0.1` and `localhost` when a file is missing or the certificate has expired. Under OrgMe, `ORGME_SUBSYSTEM_DIR` and `ORGME_TOKEN_FILE` switch on the data folder, HTTPS on port 8082 with the certificate in `tls/` of the data folder, the bearer token, and the file routes, and the UI package `erechnung/ui` shows the files ([ADR-0010](adr/ADR-0010.md)).

`make run` serves the API from the image at `https://127.0.0.1:8449`, in a pod with Odisee. With the image of the login service `rbe/orgme-login` on the machine, it also starts that service and prints its sign-in link, and `make sign-in` prints a new one. The files are in the folder `data/`, or in the folder that `DATA_DIR` names. The README shows an example, and [ADR-2026-12-23-fj8](adr/ADR-2026-12-23-fj8.md) has the rules. The JAR serves the API without a container:

```bash
java -jar build/dist/erechnung.jar --serve
```

`POST /invoices` creates a ZUGFeRD PDF (`-p`). `POST /invoices/extract` extracts XML (`-x`). `POST /invoices/check` checks PDF/A-3 and EN 16931 (`-k`). `POST /invoices/pdfa` converts to PDF/A-3B (`-a`). `POST /invoices/from-template` fills a Writer template (`-w`). `POST /invoices/embed` adds the XML of an invoice JSON to a PDF/A-3 file that another program made, such as `rbe/odisee`.

In subsystem mode, `POST /invoice-numbers` gives the next invoice number `MNNZZZZ` of a tenant `M` and a number range `NN`. `POST /invoices/{number}/sent` makes the number final. `DELETE /invoices/{number}` deletes an invoice that was not sent, and frees its number when it is the last of its range ([ADR-0011](adr/ADR-0011.md)). `GET /buyers` lists the buyers of the invoices, `POST /buyers/link` and `POST /buyers/unlink` set and remove the link of a buyer to a person of OrgMe, and `GET /persons?id=` answers the buyers of one person ([ADR-2027-01-01-swc](adr/ADR-2027-01-01-swc.md)). `GET /person-links` lists the links, and `POST /person-links` moves or removes one.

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
