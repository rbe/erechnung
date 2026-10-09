# E-Rechnung Project

## Overview
This project is a Java application designed for handling electronic invoices (E-Rechnung).
It uses the Mustang Project library for ZUGFeRD/Factur-X compliance and Apache POI for Excel processing.
The application also includes a command-line interface built with Picocli.

## Tech Stack
- **Language:** Java
- **Build System:** Gradle 9.8.1 (Kotlin DSL)
- **Key Libraries:**
 - `org.mustangproject:library`: For ZUGFeRD/Factur-X e-invoice generation and reading.
 - `org.mustangproject:validator`: For validating a ZUGFeRD/Factur-X PDF or XML file.
 - `com.fasterxml.jackson.core:jackson-databind`: For the Writer-template invoice JSON.
 - `org.apache.poi:poi-ooxml`: For reading and writing Microsoft Excel files.
  - `info.picocli:picocli`: For command-line argument parsing.
  - `org.slf4j` & `log4j`: For logging.
- **Testing:** JUnit 5, XMLUnit.

## Project Structure
- `src/main/java/eu/artofcoding/erechnung`: Root package.
  - `application`: Contains the application entry point (`Main` class).
  - `domain`: Contains domain logic and models.

## Build and Run

### Build
To build the project and create a shadow JAR (fat JAR):
```bash
./gradlew clean build
```

### Run
The main class is configured as `eu.artofcoding.erechnung.application.Main`.
After building the shadow JAR, you can run it using:
```bash
java -jar build/libs/erechnung-1.0.0.jar
```

### Command-Line Interface (CLI)
Pass one operation per invocation.

One Excel workbook belongs to one tenant. The workbook columns (`BUNDESLAND`, `USTID`, `LAND`, `ZBED_TAGE`, `ZBED_TEXT`, `KLEINUNTERNEHMER`, `Nummernkreise`) are the invoice contract. `BUNDESLAND` is the tenant's state (`BE`, `NW`, …) and selects which public holidays move the due date. The tool embeds an EN 16931 ZUGFeRD invoice into an existing visual PDF named `{Mandant}{Prefix}{Rechnungsnr}.pdf`.

`erechnung.properties` in the working directory overrides the classpath file:
- `erechnung.book.path` — tenant workbook
- `erechnung.outboundInvoice.path` — directory that holds the visual PDFs

#### Create a ZUGFeRD PDF
```bash
java -jar build/libs/erechnung-1.0.0.jar -p -t 1 -c 1 -i 567
```

#### Check PDF/A-3 and the EN 16931 schematron
Exit code 1 means the file is invalid.
```bash
java -jar build/libs/erechnung-1.0.0.jar -k invoice.zugferd.pdf
```

#### Extract the embedded XML
```bash
java -jar build/libs/erechnung-1.0.0.jar -x -f invoice.zugferd.pdf
```

#### Convert a PDF to PDF/A-3B
```bash
java -jar build/libs/erechnung-1.0.0.jar -a input.pdf -o output.pdf
```

#### Writer template and JSON
Fill a LibreOffice Writer template from invoice JSON, convert it to PDF/A-3 with LibreOffice (`soffice` on `PATH`, or the `SOFFICE` variable), embed Factur-X / ZUGFeRD XML from the same JSON, and validate the PDF. Placeholder names are the constants in `eu.artofcoding.erechnung.domain.invoice.TemplateFields`. Put every `${line.*}` placeholder in one table row. Samples live in `examples/`.

```bash
java -jar build/libs/erechnung-1.0.0.jar -w -j examples/invoice.json -d examples/invoice-template.odt -u invoice.pdf
```

LibreOffice is required for that command. Unit tests cover template filling, XML, and validation without installing it.

For a full list of commands and options, run:
```bash
java -jar build/libs/erechnung-1.0.0.jar --help
```

## Configuration
- **Group:** `eu.artofcoding.erechnung`
- **Version:** `1.0.0`
- **Java Version:** 25 (Gradle toolchain, source compatibility, and target compatibility).

---

# Agents

This document defines the specialized AI agents involved in the development and maintenance of the eRechnung project.

## Architecture

- **Role:** System Architect
- **Responsibilities:**
    - Designing the overall system architecture, including the domain model, application layers, and CLI structure.
    - Evaluating and selecting libraries and frameworks appropriate for project requirements.
    - Ensuring the application's design is scalable, maintainable, and robust.
    - Defining APIs and interfaces between modules.

## Development

- **Role:** Java Developer
- **Responsibilities:**
    - Implementing the core logic of the application, including ZUGFeRD/Factur-X compliance and Excel parsing.
    - Implementing the CLI commands and options.
    - Maintaining the Gradle build configuration (`build.gradle.kts`).
    - Implementing error handling, logging, and application configuration.

## Testing

- **Role:** Quality Assurance Engineer
- **Responsibilities:**
    - Writing comprehensive unit tests using JUnit 5 for the domain and application logic.
    - Developing tests to validate the generated XML outputs using XMLUnit.
    - Integrating automated tests into the development lifecycle.
    - Conducting regression testing to ensure code changes do not break existing functionality.

## CI/CD (Continuous Integration/Continuous Deployment)

- **Role:** DevOps Engineer
- **Responsibilities:**
    - Managing and configuring the Git repository.
    - Setting up and maintaining CI/CD pipelines using GitHub Actions.
    - Automating the build, test, and release process.
    - Deploying application updates and managing versions.