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
- `domain` — domain logic and models. Separate domain logic from application and infrastructure concerns. `domain` must not depend on `application`.

`shared/openapi.json` is the HTTP contract. `client/` is the TypeScript package `@rbe/erechnung-client`. The Gradle project, Makefile, Containerfile, and `scripts/` stay at the repository root so `make`, the shadow JAR, and the image keep their paths.

Model the domain accurately. Invoices, line items, tenants, and related business objects are first-class domain objects. Prefer immutable domain objects, and use records for immutable value objects where appropriate. Define clear interfaces between layers before implementing. Keep the design scalable, maintainable, and robust. For testability, avoid static state and use constructor injection.

Map Excel cells into the domain model, including differing types and formats. Follow ZUGFeRD/Factur-X profiles BASIC, COMFORT, and EXTENDED, the XML schema, and required fields.

## Build and run

- The Makefile is the interface. A laptop and CI run the same targets. Workflow YAML calls `make`.
- Do not commit private data.
- Do not weaken the workflow contract test to make a one-off pass.
- The shadow JAR and the container image leave out `.claude/`, `AGENTS.md`, and `docs/`. `.containerignore` lists those paths. `make publish-container` stages only the tested JAR and the entrypoint.

Local build and test use the Makefile. Recipes call the Gradle wrapper, so a system Gradle install is not required. LibreOffice is not required for these targets. `make` should pass without warnings.

```bash
make
make setup
make build
make test
make report
make docs
make package
make image
make publish-container
make publish-github
make cleanup-container-versions
make cleanup-github-releases
```

`make` runs `build`, `test`, and `report`. `make setup` resolves the runtime and test classpaths. `make build` compiles main and test sources and writes the runnable shadow JAR, built with the `shadowJar` plugin (resource transforms and other packaging requirements when needed), to `build/libs/erechnung-1.0.0.jar`. `make package` writes that same JAR. `make test` writes JUnit results and a JaCoCo coverage report. `make report` writes `build/pipeline-report` (`index.html` and `summary.md`) from make and Gradle logs, JUnit output, JaCoCo coverage, the shadow JAR, and container or release metadata when those files exist. `make docs` renders `docs/` to HTML under `build/docs`. `make image` builds the container from the JAR already in `build/libs` and does not push it. Podman is required for `make image` and `make publish-container`.

`.gitignore` lists `.claude/`, `AGENTS.md`, `docs/`, and other instruction and private files. The JAR task excludes those paths, and `.containerignore` keeps them out of the image context, so the published JAR and image are the tested build from `build`.

Define every dependency version in `gradle/libs.versions.toml` (version catalog). Dependency management also includes BOMs and Gradle's resolution strategy. Keep custom tasks in `build.gradle.kts` unless they are large enough for a `buildSrc` plugin. GitHub Actions runs `.github/workflows/ci.yml`. Its jobs are `setup`, `build`, `test`, `docs`, `publish-container`, `publish-github`, and `report`, and each job calls the Makefile target with the same name. Artifacts move from `setup` to `build` to `test` to the publish jobs, and `report` reads those artifacts, so a later job does not repeat an earlier job. `docs` runs beside that chain and uploads the rendered HTML. `build` uploads the shadow JAR. `publish-container` and `publish-github` download that JAR. `report` is last. It runs when a publish job is skipped or failed, and it uploads one `report` artifact a developer can open. The application pipeline does not publish to npm. `.github/workflows/publish-client.yml` publishes `@rbe/erechnung-client` to GitHub Packages from a `client-v*` tag. A push to `master` or `main` runs `publish-container` and `publish-github` after `build` and `test` succeed, then `report`. A push to any other branch skips both publish jobs and still runs `report`. `workflow_dispatch` runs one selected job on the chosen branch. Selecting `publish-container` or `publish-github` also runs `build` and `test`, and that manual run may publish; `report` runs after it. Selecting only `report` leaves `test` skipped, so `report` stays skipped. The workflow environment variables are `VERSION` (the Gradle JAR version, `1.0.0`) and `IMAGE` (`ghcr.io/rbe/erechnung`). The published image tag and the GitHub release are not `VERSION`. They are the nearest git tag `vMAJOR.MINOR.PATCH` on the commit, without the leading `v`, plus a hyphen and `GITHUB_RUN_NUMBER`. Publish fails when that tag is missing. When optimizing the build, use build scans and the build cache. `scripts/` may hold shell, Groovy, or Kotlin helpers (release tagging, version bumps, local integration tests).

`make publish-container` builds `ghcr.io/rbe/erechnung` from the shadow JAR already in `build/libs` and pushes it. It does not run Gradle. Set `GH_TOKEN` or `GITHUB_TOKEN` (packages write permission) in the environment. The token is not printed. Podman must be on `PATH`. CI sets `PODMAN_ROOTFUL=1`. The image tag is `$IMAGE:$PUBLISH_VERSION`, for example `ghcr.io/rbe/erechnung:1.0.0-42` when the nearest tag is `v1.0.0` and the GitHub run number is `42`. The same image is also tagged `:latest`. `latest` is a tag on that package version, not another version. The image is not tagged with a commit sha or with the bare `v*` tag. `make image` builds that image and does not push. After the push succeeds, `make cleanup-container-versions` keeps that package version and exactly one former package version, and deletes every older package version of the image. If only one package version exists, it deletes nothing. The `publish-container` job calls that target only after `make publish-container` succeeds. A skipped or failed publish does not delete package versions.

`make publish-github` creates the GitHub release named by that same `MAJOR.MINOR.PATCH-RUN` version and attaches the shadow JAR already in `build/libs`. It does not also create a `v*` release. It is separate from the default `make` target. Set `GH_TOKEN` or `GITHUB_TOKEN` (contents write permission). The token is not printed. `gh` must be on `PATH`. CI runs `build` and `test`, then `publish-github`, on a push to `master` or `main` and when `workflow_dispatch` selects `publish-github`. The release is created when it is missing. After that publish succeeds, `make cleanup-github-releases` keeps that release and exactly one former release, and deletes every older release. If only one release exists, it deletes nothing. The `v*` git tag that supplied the version is not deleted. The `publish-github` job calls that target only after `make publish-github` succeeds. A skipped or failed publish does not delete releases.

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

- Checked exceptions for recoverable domain errors; unchecked exceptions for programming errors. Propagate meaningful exceptions. Do not catch `Exception` or `Throwable` without a good reason.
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

## Notes

- [Waves](docs/WAVES.md)
- [Features](docs/FEATURES.md)
- [Bugs](docs/BUGS.md)
- [Pipeline rules](docs/pipeline-rules.md)
