# E-Rechnung

Java application for electronic invoices (E-Rechnung). Group `eu.artofcoding.erechnung`, version `1.0.0`. When the tech stack or project structure changes, update this file.

## Tech stack

- Java 25 (Gradle toolchain, source compatibility, and target compatibility), required to build.
- Gradle 9.8.1, Kotlin DSL only (`build.gradle.kts`).
- `org.mustangproject:library` — generate and parse ZUGFeRD/Factur-X.
- `org.mustangproject:validator` — validate a ZUGFeRD/Factur-X PDF or XML file.
- `com.fasterxml.jackson.core:jackson-databind` — Writer-template invoice JSON.
- `org.apache.poi:poi-ooxml` — read and write Excel.
- `info.picocli:picocli` — command-line parsing.
- Container image `ghcr.io/rbe/erechnung`, built with Podman from one `Containerfile`. It runs the tested shadow JAR on Eclipse Temurin 25 JRE (`docker.io/library/eclipse-temurin:25-jre`). Do not switch this image to a GraalVM native binary as the first runtime. `nativeCompile` needs a GraalVM JDK and a C toolchain, plus reachability metadata for Mustang, Apache POI, and the PDF libraries they load by reflection. Toolchain detection stays off so a JAR build does not download GraalVM. The entrypoint runs `/opt/erechnung/erechnung` when that binary exists; that path is the later native-image slot.

Choose libraries and frameworks for ZUGFeRD/Factur-X compliance first, and prefer maintained ones with active communities. Log only through `org.slf4j` and `log4j`, never `System.out` or `System.err`. DEBUG is trace data, INFO lifecycle events, WARN recoverable issues, ERROR failures. Log important operations at those levels.

## Layout

`server/src/main/java/eu/artofcoding/erechnung`

- `application` — entry point (`Main`), the CLI, and the local HTTP API. The CLI stays thin: it delegates to domain or application services and contains no business logic.
- `domain` — domain logic and models. Separate domain logic from application and infrastructure concerns. `domain` does not import `application`.

`shared/openapi.json` is the HTTP contract. `client/` is the TypeScript package `@rbe/erechnung-client`. The Gradle project, Makefile, Containerfile, and `scripts/` stay at the repository root so `make`, the shadow JAR, and the image keep their paths.

Model the domain accurately. Invoices, line items, tenants, and related business objects are first-class domain objects. Prefer immutable domain objects, and use records for immutable value objects where appropriate. Define clear interfaces between layers before implementing. Keep the design scalable, maintainable, and robust. For testability, avoid static state and use constructor injection.

Map Excel cells into the domain model, including differing types and formats. The implemented ZUGFeRD/Factur-X profile is EN 16931. Follow that profile, the XML schema, and its required fields. BASIC, COMFORT, and EXTENDED are not implemented.

## Build and run

- The Makefile is the interface. A laptop and CI run the same targets. Workflow YAML checks out, moves artifacts, logs in to GHCR, and calls `make`.
- Podman is the only container engine.
- Do not commit private data.
- Do not weaken the workflow contract test to make a one-off pass.
- Git tracks `.claude/`, `AGENTS.md`, `docs/`, and the other instruction files. `.gitignore` does not list `.claude/`. The JAR task excludes those paths, and `.containerignore` keeps them out of the image. `make publish-container` stages the tested JAR and the entrypoint.

Local build and test use the Makefile. Recipes call the Gradle wrapper (`./gradlew`), so a system Gradle install is not required. The Java 25 toolchain supplies the JDK. LibreOffice is not required for these targets. `make` should pass without warnings.

```bash
make
make help
make ci
make setup
make build
make test
make report
make docs
make image
make publish-container
make publish-github
make cleanup-container-versions
make cleanup-github-releases
make cleanup-actions-artifacts
```

`make` with no goal lists the targets. `make ci` runs `setup`, `build`, `test`, `docs`, and `report`, and does not publish. `make setup` resolves the runtime and test classpaths into the Gradle cache. `make build` compiles main and test sources and writes the runnable shadow JAR, built with the `shadowJar` plugin (resource transforms and other packaging requirements when needed), to `build/libs/erechnung-1.0.0.jar`, and stages that file at `build/dist/erechnung.jar`. `make test` writes JUnit results and a JaCoCo coverage report. `make report` writes `build/report/index.md` from logs, summaries, and job results. `make docs` renders `docs/` to HTML under `build/docs`. `make image` builds the container from the JAR in `build/dist` and does not push it. Podman is required for `make image` and `make publish-container`.

Define every dependency version in `gradle/libs.versions.toml` (version catalog). Dependency management also includes BOMs and Gradle's resolution strategy. Keep custom tasks in `build.gradle.kts` unless they are large enough for a `buildSrc` plugin. GitHub Actions runs `.github/workflows/ci.yml`. Its jobs are `setup`, `build`, `test`, `docs`, `publish-container`, `publish-github`, and `report`, and each job calls the Makefile target with the same name. `setup` runs `cleanup-actions-artifacts` before any upload. `make setup`, `make build`, and `make test` are the Gradle calls. The workflow does not call Gradle. `build`, `test`, and `docs` need `setup` and run beside each other. `build` uploads only the staged JAR. `test` compiles again. `make login` reads `REGISTRY_USER` and `REGISTRY_TOKEN` and runs `podman login ghcr.io` before `make publish-container`. `publish-container` and `publish-github` download that JAR. `report` is last. It still runs when an earlier job fails or is skipped, and it uploads one `report` artifact. This repository does not publish to npm. A push to the default branch (`master`) runs both publish jobs after `build` and `test` succeed, then `report`. A push to any other branch skips both publish jobs and still runs `report`. `workflow_dispatch` runs the selected job and the jobs it needs, then `report`. Selecting `publish-container` or `publish-github` also runs `build` and `test`, and that manual run may publish. A tag push does not start a run. The workflow sets `IMAGE` to `ghcr.io/rbe/erechnung` and `SDLC_DEFAULT_BRANCH` from the repository default branch. The JAR version stays `1.0.0`. The published image tag and the GitHub release come from `make version`: the nearest git tag `vMAJOR.MINOR.PATCH`, without the leading `v`, plus a hyphen and `GITHUB_RUN_NUMBER`. The tag on this repository is `v1.0.0`. Publish fails when that tag is missing or a nearer pre-release tag is closer. Publishing does not create a git tag. A default-branch publish also tags `latest`. A manual publish from any other ref tags the version only. Intermediates keep `retention-days: 1`. `report` and rendered docs keep 14. `scripts/` holds the docs renderer and the container entrypoint. Version, cleanup, and the report are makefile targets.

`make publish-container` builds `ghcr.io/rbe/erechnung` from the staged JAR and pushes it. It does not run Gradle. Set `GH_TOKEN` or `GITHUB_TOKEN` (packages write permission) in the environment. The token is not printed. Podman must be on `PATH`. The image tag is `$IMAGE:$version`, for example `ghcr.io/rbe/erechnung:1.0.0-42` when the nearest tag is `v1.0.0` and the GitHub run number is `42`. The tags come from `make publish-tags`. On the default branch, and on a laptop where `GITHUB_REF` is unset, that list is the version and `latest`. A manual publish from any other ref pushes the version only. `latest` is a tag on that package version, not another version. The image is not tagged with a commit sha or with the bare `v*` tag. `make image` builds that image and does not push. After a default-branch push succeeds, `make cleanup-container-versions` keeps that run and the next-lower run number on the same `MAJOR.MINOR.PATCH` line. It leaves a package version that still wears `latest` or any tag other than `MAJOR.MINOR.PATCH-<run>`. A missing GHCR package (HTTP 404) is an empty list, so the first cleanup deletes nothing. A publish whose ref is not the default branch skips cleanup. The `publish-container` job calls that target only after `make publish-container` succeeds. A skipped or failed publish does not delete package versions. `.github/workflows/publish-client.yml` publishes `@rbe/erechnung-client` to GitHub Packages from a `client-v*` tag and is not a job in ci.yml.

`make publish-github` creates the GitHub release named by that same `MAJOR.MINOR.PATCH-run` version and attaches the staged shadow JAR. It does not also create a `v*` release. It is separate from `make ci`. Set `GH_TOKEN` or `GITHUB_TOKEN` (contents write permission). The token is not printed. `gh` must be on `PATH`. CI runs `build` and `test`, then `publish-github`, on a push to `master` and when `workflow_dispatch` selects `publish-github`. The release is created when it is missing. After a default-branch publish succeeds, `make cleanup-github-releases` keeps that release and the next-lower run on the same line, and does not delete a name that is not `MAJOR.MINOR.PATCH-<run>`. The `v*` git tag that supplied the version is not deleted. Off the default branch the cleanup deletes nothing. The `publish-github` job calls that target only after `make publish-github` succeeds. A skipped or failed publish does not delete releases.

The main class is configured as `eu.artofcoding.erechnung.application.Main`.

```bash
java -jar build/libs/erechnung-1.0.0.jar
java -jar build/libs/erechnung-1.0.0.jar --help
podman run --rm -v "$PWD:/data" ghcr.io/rbe/erechnung:latest --help
```

`--help` lists every command and option. The container's working directory is `/data`. The Writer-template command still needs LibreOffice, which is not in the image.

## CLI

One operation per invocation. Keep commands, options, and help intuitive. Configuration comes from command-line arguments, configuration files, or environment variables.

One Excel workbook belongs to one tenant. Columns `BUNDESLAND`, `USTID`, `LAND`, `ZBED_TAGE`, `ZBED_TEXT`, `KLEINUNTERNEHMER`, and `Nummernkreise` are the invoice contract. `BUNDESLAND` is the tenant's state (`BE`, `NW`, …) and selects which public holidays move the due date. The tool embeds an EN 16931 ZUGFeRD invoice into an existing visual PDF named `{Mandant}{Prefix}{Rechnungsnr}.pdf`.

`erechnung.properties` in the working directory overrides the classpath file:

- `erechnung.book.path` — tenant workbook
- `erechnung.outboundInvoice.path` — directory of visual PDFs

Create a ZUGFeRD PDF:

```bash
java -jar build/libs/erechnung-1.0.0.jar -p -t 1 -c 1 -i 567
```

Check PDF/A-3 and the EN 16931 schematron. Exit code 1 means the file is invalid.

```bash
java -jar build/libs/erechnung-1.0.0.jar -k invoice.zugferd.pdf
```

Extract the embedded XML:

```bash
java -jar build/libs/erechnung-1.0.0.jar -x -f invoice.zugferd.pdf
```

Convert a PDF to PDF/A-3B:

```bash
java -jar build/libs/erechnung-1.0.0.jar -a input.pdf -o output.pdf
```

Writer template: fill a LibreOffice Writer template from invoice JSON, convert it to PDF/A-3 with LibreOffice (`soffice` on `PATH`, or `SOFFICE`), embed Factur-X / ZUGFeRD XML from the same JSON, and validate the PDF. Placeholder names are the constants in `eu.artofcoding.erechnung.domain.invoice.TemplateFields`. Put every `${line.*}` placeholder in one table row. Samples are in `examples/`. LibreOffice is required for this command. Unit tests cover template filling, XML, and validation without installing it.

```bash
java -jar build/libs/erechnung-1.0.0.jar -w -j examples/invoice.json -d examples/invoice-template.odt -u invoice.pdf
```

Serve those five operations over HTTP. The API is unauthenticated and binds to `127.0.0.1:8080` unless `--host` or `--port` is set. Request and response JSON is checked against `shared/openapi.json`. Callers pass filesystem paths on this machine, the same paths the CLI accepts.

```bash
java -jar build/libs/erechnung-1.0.0.jar --serve
```

## Code

- Recoverable domain failures throw the unchecked `InvoiceException`. Programming errors stay unchecked. Propagate meaningful exceptions. Do not catch `Exception` or `Throwable` without a good reason.
- No magic strings or hardcoded file paths in source; use constants or enums.
- Keep methods short and focused. Prefer a named method to an inline comment.
- Javadoc public API methods in `domain` and `application`: why and what, not how. Document non-obvious parameters, especially ZUGFeRD profile constraints.
- Comment only logic that is not self-evident (ZUGFeRD spec workarounds, XML parsing edge cases). Do not comment out code; delete it. Git keeps the history.
- Handle nulls, empty collections, missing files, and permission errors.

## Tests

Write comprehensive JUnit 5 tests for domain and application logic, and keep them in the development lifecycle. Use `@DisplayName` on every test. Put tests in `server/src/test/java`, mirroring the main packages. The shared contract cases in `shared/contract/cases.json` run from JUnit and from `npm test` in `shared/` and `client/`. Name them `should_<expected>_when_<condition>`. One assertion concept per test method.

Use XMLUnit for ZUGFeRD/Factur-X XML. Where possible, also validate that XML against the schema. Cover invoice calculations, data mapping, XML generation, CLI argument parsing and error output, and new code paths. Regression-test so changes do not break existing behavior. File I/O uses `@TempDir`, not fixed paths.

Do not test Picocli or Mustang internals; test this project's integration with them. Prefer real objects over mocks. Mock only external I/O or third-party services.

## Roles

The System Architect, Java Developer, Quality Assurance Engineer, and DevOps Engineer follow the rules above. The architect owns the domain model, layers, CLI structure, library and framework choice, and module APIs. The developer owns application logic (including ZUGFeRD/Factur-X and Excel parsing), the CLI, `build.gradle.kts`, errors, logging, and configuration. QA owns the tests. DevOps configures the Git repository and GitHub Actions pipelines and owns release and version updates.

## Skills

Use `planning` before a behavior or design change, when choosing libraries, layers, or a ZUGFeRD profile. Use `develop` when writing or changing Java, the CLI, Excel mapping, logging, Javadoc, or Gradle build files. Use `test-review` when adding tests, reviewing a change, or checking that `make` still passes. Use `release` when changing the Makefile, `.github/workflows/ci.yml`, the container image, `publish-container`, `publish-github`, or the version.

## Notes

- [Waves](docs/WAVES.md)
- [Features](docs/FEATURES.md)
- [Bugs](docs/BUGS.md)
- [Pipeline rules](docs/pipeline-rules.md)
