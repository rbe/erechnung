---
id: H-2027-01-02-create-and-check
title: Create an invoice, check it, and log why a PDF is converted
adrs: [ADR-0002, ADR-0004]
skills: [r-plan, r-develop, r-jvm, r-review]
roadmap: [W-1, W-2]
proposals: [P-1, P-2]
---

# Create an invoice, check it, and log why a PDF is converted

## Plan

One test runs the create command (`-p`) on a plain PDF and then the check command (`-k`) on the result, and `PdfUtils` logs which PDF/A rules a PDF breaks before it converts the PDF. Out of scope: the Writer template command (`-w`), because it needs LibreOffice or Odisee, and a change of an HTTP route.

- What main did already: `OutboundInvoiceTest` checks a created PDF through the classes, not through the commands. No test expected exit code 0 of `-k`. `ensurePdfA` logged only that the PDF is not PDF/A-3.
- Output: the log line of the conversion names the reason. The reason is the list of broken rules, or the PDF/A version when the PDF is valid PDF/A of another version, or the statement that veraPDF could not read the PDF.
- Edge cases: a rule that many objects break stands once. After 20 rules, a line says that more are left out, as in the error text that exists.
- security: no listener, no secret, no new input.
- privacy: the log names rules of the PDF/A standard and the path of the PDF, which the line named before. It holds no text of the invoice.
- ux: no screen.
- api: no route and no body changes. `shared/openapi.json` only raises the version.
- observability: one log entry for each conversion, at INFO as before.
- performance: no further validation runs. The reason comes from the validation that exists.
- size: normal, because more than 3 files change.
- boundary: `PdfUtils` owns the PDF/A check and its texts. The test calls only the commands of `Main`, and it uses a data folder of its own.
- rules: [ADR-0002](../adr/ADR-0002.md), [ADR-0003](../adr/ADR-0003.md), [ADR-0004](../adr/ADR-0004.md), [ADR-0005](../adr/ADR-0005.md), [ADR-0006](../adr/ADR-0006.md).

## Develop

- jvm: the language skill for the Java files.
- `CreateAndCheckCommandTest` runs `-p` on a plain PDF and expects exit code 0 of `-k` for the created file and exit code 1 for the plain PDF. It found no fault in the created invoice.
- `PdfUtils.ensurePdfA` logs the reason of the conversion: the broken rules, the other PDF/A version, or that veraPDF could not read the file. `PdfUtilsTest` has a test for each case, and one test that no reason stands in the log when the PDF is PDF/A-3 already.
- The version is 1.8.1.
- Decided: the error text of a failed conversion also names each broken rule once, because both texts share one method. If wrong: the text does not show how often a rule is broken.
- Decided: a PDF that declares no PDF/A version is checked against PDF/A-3B, because that is the target of the conversion. veraPDF takes PDF/A-1B without this setting, and the log then named rules that do not apply. A declared version is still checked as declared. If wrong: the log names rules of a version that the reader does not expect.
- Decided: a file that veraPDF cannot parse counts as unreadable, because veraPDF answers it with an empty result, and the log would show an empty list of rules. The error text of a failed conversion then says "could not read" and not "is not PDF/A-3B". If wrong: a program that compares this text does not find it.
- `r-review` runs the gates.

## Review

Not invoked yet.
