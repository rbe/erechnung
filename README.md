# E-Rechnung

E-Rechnung creates and checks ZUGFeRD and Factur-X invoices. The delivered product is the container image `ghcr.io/rbe/erechnung`, built from the tested shadow JAR, and the launcher that `make install` writes.

## Setup

The host needs Make, Git, and Podman. Gradle runs in Podman in the image `docker.io/library/gradle:9.8.1-jdk25`. In a checkout, `make` lists the targets. `make ci` resolves dependencies, compiles the sources, checks EditorConfig, the format, and the lint rules, runs the unit tests and the coverage of the change, renders the docs, and writes `build/report/index.md`. It does not publish. The Makefile runs Gradle 9.8.1, the version of the wrapper, in that image. `make build` writes the runnable JAR `build/dist/erechnung.jar`. The workflow sets `IMAGE` to `ghcr.io/rbe/erechnung` and `SDLC_DEFAULT_BRANCH` from the repository default branch. The version of the JAR stands in `build.gradle.kts`. The published image tag uses the nearest git tag, `v1.0.0`, with the leading `v` removed, plus the GitHub run number, such as `1.0.0-42`. `make docs` runs Python in Podman and writes HTML under `build/docs`.

`make image` needs Podman. It builds the image from the JAR in `build/dist` and does not push. `make publish-container` builds that same image and pushes it.

## Pipeline

The workflow file is `.github/workflows/ci.yml` (CI). Each job runs the Makefile target with the same name. An arrow means `needs`. `build`, `test`, and `docs` need `setup` and run beside each other. `report` waits for every earlier job. The pipeline rules are in [docs/pipeline-rules.md](docs/pipeline-rules.md).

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

After `make publish-container` succeeds on the default branch, `make cleanup-container-versions` keeps that run and the next-lower run number on the same `MAJOR.MINOR.PATCH` line. It leaves a version that still has `latest` or any tag other than `MAJOR.MINOR.PATCH-<run>`. A missing GHCR package is an empty list. Off the default branch the cleanup deletes nothing. A skipped or failed publish does not delete anything. `make publish-container` reads `IMAGE` and needs Podman on `PATH`. The command prints no token. Intermediates expire after one day. `report` and the rendered docs expire after 14 days.

## Run

`java -jar build/dist/erechnung.jar --help` lists every command.

The container runs that same JAR on Eclipse Temurin 25 JRE (`docker.io/library/eclipse-temurin:25-jre`). Its image command is `--help`, so `podman run` with no extra arguments prints help and exits 0. A bare `java -jar` run does not print help: it writes `No operation selected. Run with --help.` to the error stream and exits with code 2. Mount the working directory at `/data`:

```bash
podman run --rm -v "$PWD:/data" ghcr.io/rbe/erechnung:latest --help
```

The Writer-template command needs LibreOffice, which is not in the image. The HTTP API of `make run` uses Odisee instead, as the next section shows. Build a local image with `make build` and then `make image`. After `make image`, `make install` writes the launcher `~/.local/bin/erechnung` (`$PREFIX/bin/erechnung` when `PREFIX` is set). The launcher runs `localhost/erechnung:local` when it exists, else `ghcr.io/rbe/erechnung:latest`, with the working directory at `/data`. `make uninstall` removes it.

## HTTP API

The jar can serve the same five operations over HTTPS. Without `ORGME_TOKEN_FILE` and without the login service there is no authentication. It binds to `127.0.0.1:8449` unless you pass `--host` or `--port`. Port 8449 is the host port of erechnung, the default of `--port`; host ports 8080 and 8443 stay free for other projects. The contract is `shared/openapi.json`. Callers send JSON and pass filesystem paths on the machine or in the container that runs the server. The server listens with HTTPS only. It reads the certificate `tls/cert.pem` and the key `tls/key.pem` from the working directory. The image entry point writes a new self-signed certificate for `127.0.0.1` and `localhost` when a file is missing or the certificate has expired. Under OrgMe, `ORGME_SUBSYSTEM_DIR` and `ORGME_TOKEN_FILE` switch on the data folder, HTTPS on port 8082 with the certificate in `tls/` of the data folder, the bearer token, and the file routes, and the UI package `erechnung/ui` shows the files (ADR-0010).

`make run` serves the API from the image. The host needs only Make and Podman. It starts the pod `erechnung-pod` with the API at `https://127.0.0.1:8449` and with Odisee, which makes the PDF of `POST /invoices/from-template` ([ADR-2026-12-23-fj8](docs/adr/ADR-2026-12-23-fj8.md)). It uses the image `localhost/odisee:local`, which `make build` and `make image` in the checkout of `rbe/odisee` build. A checkout from before the new name needs `git pull` first. `ODISEE_IMAGE` names another image. The image `ghcr.io/rbe/odisee26:latest` of 2026-11-14 is too old for this pod.

```bash
make build
make run                                   # the files are in the folder data/
make run DATA_DIR="$HOME/Documents/Invoices"   # or in a folder of yours
make stop
```

Copy the invoice JSON and the Writer template into the data folder, and name them relative to it. Odisee can need about a minute to start:

```bash
cp examples/invoice.json examples/invoice-template.odt data/
curl -k https://127.0.0.1:8449/invoices/from-template -H "Content-Type: application/json" \
  -d '{"json": "invoice.json", "template": "invoice-template.odt", "output": "invoice.pdf"}'
```

The PDF is then `data/invoice.pdf`. Odisee keeps each filled template in memory until `make stop`. `make pod-test` makes and checks this invoice in a pod of its own.

With the image of the login service [rbe/orgme-login](https://github.com/rbe/orgme-login) on your machine, `make run` starts that service too and prints its sign-in link. Only a signed-in browser or a program with a token may then call the API. This works only on the port 8449: with another `HOST_PORT` the API has no sign-in. `make sign-in` prints a new link. `https://127.0.0.1:8449` shows that you are signed in, and its "Sign out" opens the page of the login service. The API follows within one minute. `make stop` leaves the login service running, because other apps use it too.

A program such as `curl` cannot sign in, so give the API a token file. Write a long random text into a file with mode `600`, and name it by its absolute path:

```bash
ORGME_TOKEN_FILE="$HOME/.config/erechnung-token" make run
curl -k https://127.0.0.1:8449/tools -H "Authorization: Bearer $(cat "$HOME/.config/erechnung-token")"
```

`make demo-data` writes invented invoices and two PDF files to check to `build/demo`, for a test without your own data. `make demo-data` of `rbe/orgme` calls it for the demo data of OrgMe.

The JAR serves the API without a container too. It then needs LibreOffice on the machine for `POST /invoices/from-template`. The certificate must be in `tls/`:

```bash
java -jar build/dist/erechnung.jar --serve
```

`POST /invoices` creates a ZUGFeRD PDF (`-p`). `POST /invoices/extract` extracts XML (`-x`). `POST /invoices/check` checks PDF/A-3 and EN 16931 (`-k`). `POST /invoices/pdfa` converts to PDF/A-3B (`-a`). `POST /invoices/from-template` fills a Writer template (`-w`). `POST /invoices/embed` adds the XML of an invoice JSON to a PDF/A-3 file that another program made, such as `rbe/odisee`.

In subsystem mode, `POST /invoice-numbers` gives the next invoice number `MNNZZZZ` of a tenant `M` and a number range `NN`. `POST /invoices/{number}/sent` makes the number final. `DELETE /invoices/{number}` deletes an invoice that was not sent, and frees its number when it is the last of its range (ADR-0011). `GET /invoices` lists the invoices, and `GET /invoices/{number}` reads one. `GET /buyers` lists the buyers of the invoices, `POST /buyers/link` and `POST /buyers/unlink` set and remove the link of a buyer to a person of OrgMe, and `GET /persons?id=` answers the buyers of one person (ADR-2027-01-01-swc). `GET /person-links` lists the links, and `POST /person-links` moves or removes one.

Inside OrgMe, the assistant can list and read invoices, delete a draft, and check a PDF. This works only after you turn on the switch „Werkzeuge von erechnung“ in OrgMe under Einstellungen. OrgMe itself writes drafts and marks an invoice as sent (ADR-2026-12-30-7fx).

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
