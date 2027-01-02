# Glossary

Each row is one term that the user and the agents use for one thing. `r-record` writes each row. The communication contract says when an agent reads this file.

| Term | Meaning | Path |
| --- | --- | --- |
| ADR | An architecture decision record: one file that states a rule for every change, with the reason. | `docs/adr/` |
| application layer | The package `application`, which holds the entry point `Main`, the command line, and the local HTTP API. | `server/src/main/java/eu/artofcoding/erechnung/application` |
| assistant tool | One function of E-Rechnung that the assistant of OrgMe can call. | `server/src/main/java/eu/artofcoding/erechnung/application/http/AssistantTools.java` |
| board | The files that record open work and rules: the roadmap, the ADRs, the history files, and the glossary. | `docs/` |
| Bundesland | The German state of a tenant, which selects the public holidays that move the due date of a payment. | `server/src/main/java/eu/artofcoding/erechnung/domain/data/Bundesland.java` |
| CI | Continuous integration: the GitHub Actions workflow that runs one Make target for each job. | `.github/workflows/ci.yml` |
| client | The TypeScript package `@rbe/erechnung-client`, which `publish-client.yml` publishes on a `client-v*` tag. | `client/src/index.ts` |
| contract | The file `shared/openapi.json`, which describes each route, each body, and each status of the HTTP API. | `shared/openapi.json` |
| domain layer | The package `domain`, which holds the invoice logic and the models and does not import the application layer. | `server/src/main/java/eu/artofcoding/erechnung/domain` |
| due date | The payment due date: the invoice date plus the payment term in days, moved to the next business day when it falls on a weekend or a state holiday. | `server/src/main/java/eu/artofcoding/erechnung/domain/data/PaymentDueDate.java` |
| E-Rechnung | The name of this project: it creates and checks ZUGFeRD and Factur-X invoices from the command line and over HTTP. | `server/src/main/java/eu/artofcoding/erechnung/application/Main.java` |
| EN 16931 | The one ZUGFeRD and Factur-X profile that this project implements; BASIC, COMFORT, and EXTENDED are not implemented. | `server/src/main/java/eu/artofcoding/erechnung/domain/data/Constants.java` |
| Factur-X | The French name of the same hybrid invoice format as ZUGFeRD: a PDF with an embedded XML invoice. | `server/src/main/java/eu/artofcoding/erechnung/domain/zugferd/ZugferdConverter.java` |
| gate | One of the six checks `make editorconfig`, `make format`, `make lint`, `make test`, `make integration`, and `make coverage`. | `Makefile` |
| history file | The record of one closed task: what each stage did and what each gate returned. | `docs/history/` |
| HTTP API | The local server that `--serve` starts with HTTPS on `127.0.0.1:8449`, or on `127.0.0.1:8082` in subsystem mode, which offers the five operations of the command line and, with `ORGME_TOKEN_FILE` or the login service, refuses a caller that it does not know. | `server/src/main/java/eu/artofcoding/erechnung/application/http/InvoiceHttpServer.java` |
| inbound invoice | An invoice that this project reads from a file, so that it can extract or check it. | `server/src/main/java/eu/artofcoding/erechnung/domain/zugferd/InboundInvoice.java` |
| invoice number | The number `MNNZZZZ` of one invoice in subsystem mode: tenant `M` from 1 to 9, number range `NN`, and a running number of at least four digits. | `server/src/main/java/eu/artofcoding/erechnung/domain/numbering/InvoiceNumber.java` |
| InvoiceException | The unchecked exception that code throws for a recoverable domain failure. | `server/src/main/java/eu/artofcoding/erechnung/domain/InvoiceException.java` |
| LibreOffice | The office program that converts a filled Writer template to PDF; the container image does not hold it, and Odisee replaces it in the pod of `make run`. | `server/src/main/java/eu/artofcoding/erechnung/application/template/LibreOfficeConverter.java` |
| login service | The program of `rbe/orgme-login` that signs the browser of the owner in, for OrgMe and each app that runs on its own. | `server/src/main/java/eu/artofcoding/erechnung/application/http/LoginService.java` |
| Mustang | The library `org.mustangproject` that writes, reads, and validates ZUGFeRD and Factur-X invoices. | `gradle/libs.versions.toml` |
| number range | The Nummernkreis of a tenant: the `Nummernkreise` column of the tenant workbook, and `NN` of an invoice number in subsystem mode. | `server/src/main/java/eu/artofcoding/erechnung/domain/data/ExcelLookup.java` |
| Odisee | The document service `rbe/odisee`, whose image makes the PDF of a filled Writer template in the pod of `make run`. | `server/src/main/java/eu/artofcoding/erechnung/application/template/OdiseeConverter.java` |
| outbound invoice | An invoice that this project creates from the cells of the tenant workbook. | `server/src/main/java/eu/artofcoding/erechnung/domain/zugferd/OutboundInvoice.java` |
| PDF/A check | The check command `-k`, which validates the PDF archive format and the EN 16931 schematron and exits with code 1 for an invalid file. | `server/src/main/java/eu/artofcoding/erechnung/domain/zugferd/ZugferdValidation.java` |
| pipeline rules | The document that lists where the pipeline of this repository differs from the pipeline contract. | `docs/pipeline-rules.md` |
| Podman | The only container engine of this project; Gradle and every Make target run in a Podman container. | `Containerfile` |
| proposal | A file in `docs/proposals/` that plans work that is not built yet. | `docs/proposals/` |
| roadmap row | One file of `docs/roadmap/`: a feature, a defect, or a question that is not done. | `docs/roadmap/` |
| sent mark | The record that the owner sent an invoice to the customer; it makes the invoice number final, so it is never given again and the invoice cannot be deleted. | `server/src/main/java/eu/artofcoding/erechnung/domain/numbering/NumberRange.java` |
| shadow JAR | The single JAR with all dependencies that the build writes; it is a delivered build and the program of the container image. | `build.gradle.kts` |
| template fields | The placeholder names of a Writer template, which are the constants of one class. | `server/src/main/java/eu/artofcoding/erechnung/domain/invoice/TemplateFields.java` |
| tenant | The business that sends invoices; one Excel workbook belongs to one tenant. | `server/src/main/java/eu/artofcoding/erechnung/domain/zugferd/Tenant.java` |
| tenant workbook | The Excel workbook of one tenant, whose columns such as `BUNDESLAND` and `USTID` are the invoice contract. | `server/src/main/java/eu/artofcoding/erechnung/domain/data/ExcelColumns.java` |
| visual PDF | The ready-made PDF of an invoice, named `{Mandant}{Prefix}{Rechnungsnr}.pdf`, into which the create command embeds the XML. | `server/src/main/resources/erechnung.properties` |
| Writer template | A LibreOffice Writer file with placeholders that the template command fills from invoice JSON. | `examples/invoice-template.odt` |
| ZUGFeRD | The German hybrid invoice format: a PDF that carries a machine-readable XML invoice. | `server/src/main/java/eu/artofcoding/erechnung/domain/zugferd/ZugferdConverter.java` |
