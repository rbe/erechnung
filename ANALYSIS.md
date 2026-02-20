# Project Analysis

## Open Tasks and Findings

1.  **Check Mode Implementation**:
    *   The project lacked a "check mode" to verify PDF content against calculations. This has been implemented via the `-k` CLI option.
    *   The implementation extracts data from the PDF, recalculates line item totals (Net, Tax), and compares them with the header totals (Net, Tax, Gross).

2.  **PDF Generation Issue**:
    *   The project fails to generate ZUGFeRD PDFs because it relies on an existing PDF/A file (`src/test/resources/invoice-pdfs/152567.pdf`) which is missing from the repository.
    *   The code uses `ZUGFeRDExporterFromPDFA` which requires a PDF/A compliant input file.
    *   **Action Required**: A valid PDF/A template or mechanism to generate one needs to be provided or implemented.

3.  **Code Consistency**:
    *   `OutboundInvoice.java` contains commented-out code related to `TransactionCalculator` suggesting incomplete validation logic: `// TODO Check invoice data`.
    *   `MainTest.java` only tests data lookup (`ExcelLookup`) but does not cover the core functionality of PDF generation or extraction.

4.  **Dependencies**:
    *   The project uses `Mustangproject` for ZUGFeRD operations.
    *   `org.apache.poi` is used for Excel reading.
    *   `picocli` is used for command-line arguments.

5.  **Recommendations**:
    *   Implement proper unit and integration tests for PDF generation and extraction.
    *   Add a mechanism to generate or provide the required PDF/A template.
    *   Refactor `InboundInvoice` to decouple file reading from processing for better testability (partially done in this PR).
