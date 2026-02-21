# Project Analysis

## Open Tasks and Findings

1.  **Check Mode Implementation**:
    *   **Status: Completed**.
    *   The `-k` / `--check` CLI option has been implemented.
    *   Logic verifies PDF line item totals (Net, Tax) against document header totals (Net, Tax, Gross).
    *   Unit tests in `InboundInvoiceTest.java` cover this functionality.

2.  **PDF Generation Issue**:
    *   **Status: Resolved**.
    *   The project previously failed because it required a pre-existing PDF/A input file.
    *   **Solution**: `PdfUtils.java` now provides automatic conversion of standard PDFs to PDF/A-3B compliant documents.
    *   `Domain.createZugferdPdf` uses `PdfUtils.ensurePdfA` to automatically convert input PDFs on the fly.
    *   A new CLI option `-a` / `--pdfa` allows manual conversion of PDFs.

3.  **Code Consistency**:
    *   `OutboundInvoice.java` still contains commented-out code related to `TransactionCalculator`. While not critical for the current task, it indicates potential future work for deeper validation.
    *   `MainTest.java` remains limited to data lookup tests. However, new tests (`PdfUtilsTest`, `InboundInvoiceTest`) cover the newly added core logic.

4.  **Dependencies**:
    *   The project uses `Mustangproject` for ZUGFeRD operations.
    *   `org.apache.poi` is used for Excel reading.
    *   `picocli` is used for command-line arguments.
    *   **New**: `pdfbox` (transitive via Mustangproject) is now explicitly utilized in `PdfUtils` for PDF/A conversion and validation.

5.  **Recommendations**:
    *   **Integration Testing**: While unit tests are in place, an end-to-end integration test that generates a PDF (using the new conversion logic) and then validates it with the check mode would be beneficial.
    *   **PDF Template**: The project still relies on *some* input PDF being present (even if not PDF/A). Ensure a mechanism exists to generate the base PDF if one isn't provided (e.g., from HTML or a library like OpenPDF/iText, though Mustangproject focuses on ZUGFeRD embedding).
    *   **Logging**: Enhance logging in `PdfUtils` to provide more detailed feedback on *why* a PDF failed validation before conversion.
