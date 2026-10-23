# E-Rechnung

Agent instruction files:

@gradle/SKILL.md
@src/main/java/eu/artofcoding/erechnung/application/SKILL.md
@src/main/java/eu/artofcoding/erechnung/domain/SKILL.md
@skills/architecture.md
@skills/development.md
@skills/testing.md
@skills/review.md
@skills/documentation.md

## Overview

Java application for electronic invoices (E-Rechnung). It uses the Mustang Project library for ZUGFeRD/Factur-X, Apache POI for Excel, and Picocli for the command-line interface.

## Tech stack

- **Language:** Java 25 (Gradle toolchain, source compatibility, and target compatibility)
- **Build:** Gradle 9.8.1 (Kotlin DSL)
- **Libraries:**
  - `org.mustangproject:library` — ZUGFeRD/Factur-X generation and reading
  - `org.mustangproject:validator` — validate a ZUGFeRD/Factur-X PDF or XML file
  - `com.fasterxml.jackson.core:jackson-databind` — Writer-template invoice JSON
  - `org.apache.poi:poi-ooxml` — read and write Microsoft Excel files
  - `info.picocli:picocli` — command-line argument parsing
  - `org.slf4j` and `log4j` — logging
- **Testing:** JUnit 5, XMLUnit
- **Group:** `eu.artofcoding.erechnung`
- **Version:** `1.0.0`

## Project structure

`src/main/java/eu/artofcoding/erechnung`

- `application` — application entry point (`Main`)
- `domain` — domain logic and models

## Build and run

Local build and test use the Makefile (BSD make on macOS, GNU make on Linux). Recipes call the Gradle wrapper, so a system Gradle install is not required. Java 25 is required. LibreOffice is not required for these targets.

```bash
make
```

That default runs `build` and `test`. Other targets:

```bash
make build
make test
make package
```

`make package` writes the runnable shadow JAR to `build/libs/erechnung-1.0.0.jar`.

`make publish` attaches that JAR to an existing GitHub release. It is not part of `make`. Set `RELEASE_TAG` to the release tag and `GH_TOKEN` or `GITHUB_TOKEN` to a token with contents write permission. The token is not printed. `gh` must be on `PATH`. CI runs it only from a manual workflow dispatch that sets `release_tag`, or from the Release workflow when a GitHub release is created. It does not publish to Maven Central.

The main class is configured as `eu.artofcoding.erechnung.application.Main`. After `make package`:

```bash
java -jar build/libs/erechnung-1.0.0.jar
```

## CLI

Pass one operation per invocation.

One Excel workbook belongs to one tenant. The workbook columns (`BUNDESLAND`, `USTID`, `LAND`, `ZBED_TAGE`, `ZBED_TEXT`, `KLEINUNTERNEHMER`, `Nummernkreise`) are the invoice contract. `BUNDESLAND` is the tenant's state (`BE`, `NW`, …) and selects which public holidays move the due date. The tool embeds an EN 16931 ZUGFeRD invoice into an existing visual PDF named `{Mandant}{Prefix}{Rechnungsnr}.pdf`.

`erechnung.properties` in the working directory overrides the classpath file:

- `erechnung.book.path` — tenant workbook
- `erechnung.outboundInvoice.path` — directory that holds the visual PDFs

### Create a ZUGFeRD PDF

```bash
java -jar build/libs/erechnung-1.0.0.jar -p -t 1 -c 1 -i 567
```

### Check PDF/A-3 and the EN 16931 schematron

Exit code 1 means the file is invalid.

```bash
java -jar build/libs/erechnung-1.0.0.jar -k invoice.zugferd.pdf
```

### Extract the embedded XML

```bash
java -jar build/libs/erechnung-1.0.0.jar -x -f invoice.zugferd.pdf
```

### Convert a PDF to PDF/A-3B

```bash
java -jar build/libs/erechnung-1.0.0.jar -a input.pdf -o output.pdf
```

### Writer template and JSON

Fill a LibreOffice Writer template from invoice JSON, convert it to PDF/A-3 with LibreOffice (`soffice` on `PATH`, or the `SOFFICE` variable), embed Factur-X / ZUGFeRD XML from the same JSON, and validate the PDF. Placeholder names are the constants in `eu.artofcoding.erechnung.domain.invoice.TemplateFields`. Put every `${line.*}` placeholder in one table row. Samples live in `examples/`.

```bash
java -jar build/libs/erechnung-1.0.0.jar -w -j examples/invoice.json -d examples/invoice-template.odt -u invoice.pdf
```

LibreOffice is required for that command. Unit tests cover template filling, XML, and validation without installing it.

For a full list of commands and options:

```bash
java -jar build/libs/erechnung-1.0.0.jar --help
```

## Agents

Specialized AI agent roles for development and maintenance of this project.

### Architecture

- **Role:** System Architect
- **Responsibilities:**
  - Design the overall system architecture, including the domain model, application layers, and CLI structure.
  - Evaluate and select libraries and frameworks for the project requirements.
  - Keep the design scalable, maintainable, and robust.
  - Define APIs and interfaces between modules.

### Development

- **Role:** Java Developer
- **Responsibilities:**
  - Implement the core application logic, including ZUGFeRD/Factur-X compliance and Excel parsing.
  - Implement the CLI commands and options.
  - Maintain the Gradle build configuration (`build.gradle.kts`).
  - Implement error handling, logging, and application configuration.

### Testing

- **Role:** Quality Assurance Engineer
- **Responsibilities:**
  - Write comprehensive JUnit 5 unit tests for the domain and application logic.
  - Write tests that validate generated XML output with XMLUnit.
  - Integrate automated tests into the development lifecycle.
  - Regression-test so code changes do not break existing functionality.

### CI/CD (Continuous Integration/Continuous Deployment)

- **Role:** DevOps Engineer
- **Responsibilities:**
  - Manage and configure the Git repository.
  - Set up and maintain CI/CD pipelines using GitHub Actions.
  - Automate the build, test, and release process.
  - Deploy application updates and manage versions.
