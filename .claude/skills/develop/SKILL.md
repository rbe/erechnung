---
name: develop
description: Use when writing or changing Java, the CLI, Excel mapping, logging, Javadoc, or Gradle build files.
---

# Develop

Log only through `org.slf4j` and `log4j`, never `System.out` or `System.err`. DEBUG is trace data, INFO lifecycle events, WARN recoverable issues, ERROR failures. Log important operations at those levels.

Map Excel cells into the domain model, including differing types and formats. The implemented ZUGFeRD/Factur-X profile is EN 16931. Follow that profile, the XML schema, and its required fields.

Define every dependency version in `gradle/libs.versions.toml` (version catalog). Dependency management also includes BOMs and Gradle's resolution strategy. Keep custom tasks in `build.gradle.kts` unless they are large enough for a `buildSrc` plugin.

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

- Recoverable domain failures throw the unchecked `InvoiceException`. Programming errors stay unchecked. Propagate meaningful exceptions. Do not catch `Exception` or `Throwable` without a good reason.
- No magic strings or hardcoded file paths in source; use constants or enums.
- Keep methods short and focused. Prefer a named method to an inline comment.
- Javadoc public API methods in `domain` and `application`: why and what, not how. Document non-obvious parameters, especially ZUGFeRD profile constraints.
- Comment only logic that is not self-evident (ZUGFeRD spec workarounds, XML parsing edge cases). Do not comment out code; delete it. Git keeps the history.
- Handle nulls, empty collections, missing files, and permission errors.

The developer owns application logic (including ZUGFeRD/Factur-X and Excel parsing), the CLI, `build.gradle.kts`, errors, logging, and configuration.
