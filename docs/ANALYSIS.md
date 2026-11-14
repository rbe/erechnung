# Project Analysis

## Open Tasks and Findings

1.  **Check Mode Implementation**:
    *   **Status: Completed**.
    *   The `-k` / `--check` CLI option validates PDF/A-3 and the EN 16931 schematron through Mustang's `ZUGFeRDValidator`.
    *   It does not compare invoice line totals with the header totals in this application.
    *   `InboundInvoiceTest` checks that a PDF without ZUGFeRD data fails the check. It does not cover line-total verification.

2.  **PDF Generation Issue**:
    *   **Status: Resolved**.
    *   The project previously failed because it required a pre-existing PDF/A input file.
    *   **Solution**: `PdfUtils.java` now provides automatic conversion of standard PDFs to PDF/A-3B compliant documents.
    *   `Domain.createZugferdPdf` uses `PdfUtils.ensurePdfA` to automatically convert input PDFs on the fly.
    *   A new CLI option `-a` / `--pdfa` allows manual conversion of PDFs.

3.  **Code Consistency**:
    *   `OutboundInvoice` does not contain commented-out `TransactionCalculator` code.
    *   `domain` still imports types from `application` (`Configuration`, `PdfUtils`, and `IOUtils` in `ExcelLookup`, `Domain`, and `InboundInvoice`). The `AGENTS.md` rule that `domain` must not depend on `application` is not met.
    *   `MainTest` covers workbook lookup. PDF/A conversion and the ZUGFeRD check have their own tests (`PdfUtilsTest`, `InboundInvoiceTest`).

4.  **Dependencies**:
    *   The project uses `Mustangproject` for ZUGFeRD operations.
    *   `org.apache.poi` is used for Excel reading.
    *   `picocli` is used for command-line arguments.
    *   **New**: `pdfbox` (transitive via Mustangproject) is now explicitly utilized in `PdfUtils` for PDF/A conversion and validation.

5.  **Recommendations**:
    *   **Integration Testing**: While unit tests are in place, an end-to-end integration test that generates a PDF (using the new conversion logic) and then validates it with the check mode would be beneficial.
    *   **PDF Template**: The Excel command still embeds XML into an existing visual PDF, converted to PDF/A when needed. The Writer-template command (`-w`) fills an `.odt` template and converts it with LibreOffice, which is not in the container image.
    *   **Logging**: Enhance logging in `PdfUtils` to provide more detailed feedback on *why* a PDF failed validation before conversion.
