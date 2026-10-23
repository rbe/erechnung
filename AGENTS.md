# E-Rechnung

@gradle/SKILL.md
@src/main/java/eu/artofcoding/erechnung/application/SKILL.md
@src/main/java/eu/artofcoding/erechnung/domain/SKILL.md
@skills/architecture.md
@skills/development.md
@skills/testing.md
@skills/review.md
@skills/documentation.md

Java application for electronic invoices (E-Rechnung). Group `eu.artofcoding.erechnung`, version `1.0.0`. When the tech stack or project structure changes, update this file.

## Tech stack

- Java 25 (Gradle toolchain, source compatibility, and target compatibility), required to build.
- Gradle 9.8.1, Kotlin DSL only (`build.gradle.kts`).
- `org.mustangproject:library` — generate and parse ZUGFeRD/Factur-X.
- `org.mustangproject:validator` — validate a ZUGFeRD/Factur-X PDF or XML file.
- `com.fasterxml.jackson.core:jackson-databind` — Writer-template invoice JSON.
- `org.apache.poi:poi-ooxml` — read and write Excel.
- `info.picocli:picocli` — command-line parsing.

Choose libraries and frameworks for ZUGFeRD/Factur-X compliance first, and prefer maintained ones with active communities. Log only through `org.slf4j` and `log4j`, never `System.out` or `System.err`. DEBUG is trace data, INFO lifecycle events, WARN recoverable issues, ERROR failures. Log important operations at those levels.

## Layout

`src/main/java/eu/artofcoding/erechnung`

- `application` — entry point (`Main`) and the CLI. The CLI stays thin: it delegates to domain or application services and contains no business logic.
- `domain` — domain logic and models. Separate domain logic from application and infrastructure concerns. `domain` must not depend on `application`.

Model the domain accurately. Invoices, line items, tenants, and related business objects are first-class domain objects. Prefer immutable domain objects, and use records for immutable value objects where appropriate. Define clear interfaces between layers before implementing. Keep the design scalable, maintainable, and robust. For testability, avoid static state and use constructor injection.

Map Excel cells into the domain model, including differing types and formats. Follow ZUGFeRD/Factur-X profiles BASIC, COMFORT, and EXTENDED, the XML schema, and required fields.

## Build and run

Local build and test use the Makefile (BSD make on macOS, GNU make on Linux). Recipes call the Gradle wrapper, so a system Gradle install is not required. LibreOffice is not required for these targets. `make` (build and test) should pass without warnings.

```bash
make
make build
make test
make package
```

`make` runs `build` and `test`. `make package` writes the runnable shadow JAR, built with the `shadowJar` plugin (resource transforms and other packaging requirements when needed), to `build/libs/erechnung-1.0.0.jar`.

Define every dependency version in `gradle/libs.versions.toml` (version catalog). Dependency management also includes BOMs and Gradle's resolution strategy. Keep custom tasks in `build.gradle.kts` unless they are large enough for a `buildSrc` plugin. GitHub Actions runs the build, tests, and package, and caches Gradle dependencies and build outputs. When optimizing the build, use build scans and the build cache. `scripts/` may hold shell, Groovy, or Kotlin helpers (release tagging, version bumps, local integration tests).

`make publish` attaches that JAR to an existing GitHub release. It is not part of `make`. Set `RELEASE_TAG` and `GH_TOKEN` or `GITHUB_TOKEN` (contents write permission). The token is not printed. `gh` must be on `PATH`. CI runs it only from a manual workflow dispatch that sets `release_tag`, or from the Release workflow when a GitHub release is created. It does not publish to Maven Central.

The main class is configured as `eu.artofcoding.erechnung.application.Main`.

```bash
java -jar build/libs/erechnung-1.0.0.jar
java -jar build/libs/erechnung-1.0.0.jar --help
```

`--help` lists every command and option.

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

## Code

- Checked exceptions for recoverable domain errors; unchecked exceptions for programming errors. Propagate meaningful exceptions. Do not catch `Exception` or `Throwable` without a good reason.
- No magic strings or hardcoded file paths in source; use constants or enums.
- Keep methods short and focused. Prefer a named method to an inline comment.
- Javadoc public API methods in `domain` and `application`: why and what, not how. Document non-obvious parameters, especially ZUGFeRD profile constraints.
- Comment only logic that is not self-evident (ZUGFeRD spec workarounds, XML parsing edge cases). Do not comment out code; delete it. Git keeps the history.
- Handle nulls, empty collections, missing files, and permission errors.

## Tests

Write comprehensive JUnit 5 tests for domain and application logic, and keep them in the development lifecycle. Use `@DisplayName` on every test. Put tests in `src/test/java`, mirroring the main packages. Name them `should_<expected>_when_<condition>`. One assertion concept per test method.

Use XMLUnit for ZUGFeRD/Factur-X XML. Where possible, also validate that XML against the schema. Cover invoice calculations, data mapping, XML generation, CLI argument parsing and error output, and new code paths. Regression-test so changes do not break existing behavior. File I/O uses `@TempDir`, not fixed paths.

Do not test Picocli or Mustang internals; test this project's integration with them. Prefer real objects over mocks. Mock only external I/O or third-party services.

## Roles

The System Architect, Java Developer, Quality Assurance Engineer, and DevOps Engineer follow the rules above. The architect owns the domain model, layers, CLI structure, library and framework choice, and module APIs. The developer owns application logic (including ZUGFeRD/Factur-X and Excel parsing), the CLI, `build.gradle.kts`, errors, logging, and configuration. QA owns the tests. DevOps configures the Git repository and GitHub Actions pipelines and owns release and version updates.
