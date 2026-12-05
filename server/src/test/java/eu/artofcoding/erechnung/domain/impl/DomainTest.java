package eu.artofcoding.erechnung.domain.impl;

// id: ADR-0003

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import eu.artofcoding.erechnung.domain.InvoiceException;
import eu.artofcoding.erechnung.domain.support.Configuration;
import eu.artofcoding.erechnung.domain.support.PdfUtils;
import eu.artofcoding.erechnung.domain.zugferd.OutboundInvoice;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class DomainTest {

    @TempDir Path temp;

    @Test
    @DisplayName("an invoice id that can leave the invoice directory is rejected")
    void should_throw_illegal_argument_when_invoice_id_is_a_path_traversal() throws Exception {
        Method method =
                Domain.class.getDeclaredMethod(
                        "outboundInvoicePdfPath", String.class, String.class);
        method.setAccessible(true);

        String[] maliciousInputs = {
            null,
            "../../../etc/passwd",
            "..\\..\\windows\\system32",
            "/absolute/path",
            "C:\\absolute\\path",
            "valid_part/../invalid_part",
            "valid_part\\..\\invalid_part",
            "invoice.pdf",
            "invoice*",
            "invoice?",
            "invoice:",
            "invoice|",
            "invoice<",
            "invoice>",
            "invoice\"",
            "invoiceId with spaces",
            "invoiceId\nnewline",
            "invoiceId\0nullbyte"
        };

        for (String input : maliciousInputs) {
            InvocationTargetException exception =
                    assertThrows(
                            InvocationTargetException.class,
                            () -> {
                                method.invoke(null, "1", input);
                            });
            assertEquals(IllegalArgumentException.class, exception.getCause().getClass());
            assertEquals(
                    "Invalid invoiceId: Potential path traversal attempt",
                    exception.getCause().getMessage());
        }
    }

    @Test
    @DisplayName(
            "a customer that does not own the invoice is rejected before the target file is replaced")
    void should_reject_when_invoice_customer_does_not_match() throws Exception {
        var target = Path.of("server/src/test/resources/invoice-pdfs/152567.zugferd.pdf");
        var size = Files.size(target);
        var modified = Files.getLastModifiedTime(target);

        var error =
                assertThrows(
                        IllegalArgumentException.class,
                        () -> new Domain().createZugferdPdf("1", "2", "567"));

        assertTrue(error.getMessage().contains("belongs to customer 1, not 2"), error.getMessage());
        assertEquals(size, Files.size(target));
        assertEquals(modified, Files.getLastModifiedTime(target));
    }

    @Test
    @DisplayName("an invalid staged PDF does not replace the target")
    void should_leave_target_unpublished_when_staged_pdf_is_invalid() throws Exception {
        var staging = temp.resolve("staging.pdf");
        var target = temp.resolve("out/invoice.zugferd.pdf");
        Files.writeString(staging, "not a pdf");
        Files.createDirectories(target.getParent());
        Files.writeString(target, "keep");

        assertThrows(InvoiceException.class, () -> Domain.publishValidatedPdf(staging, target));

        assertEquals("keep", Files.readString(target));
    }

    @Test
    @DisplayName("a valid staged PDF replaces the target")
    void should_publish_target_when_staged_pdf_is_valid() throws Exception {
        var source = Path.of("server/src/test/resources/invoice-pdfs/152567.pdf");
        var pdfA = PdfUtils.ensurePdfA(source);
        var staging = temp.resolve("staged.pdf");
        var target = temp.resolve("published.zugferd.pdf");
        Files.writeString(target, "keep");
        try {
            new OutboundInvoice("1", "1", "567", pdfA, staging).exportZugferdPdf();
            Domain.publishValidatedPdf(staging, target);
        } finally {
            if (!pdfA.equals(source)) {
                Files.deleteIfExists(pdfA);
            }
        }

        assertTrue(Files.isRegularFile(target));
        assertTrue(Files.size(target) > 100);
        assertFalse(Files.exists(staging));
    }

    @Test
    @DisplayName("the outbound PDF stays inside the configured invoice directory")
    void should_resolve_the_outbound_pdf_when_the_invoice_id_is_alphanumeric() throws Exception {
        Method method =
                Domain.class.getDeclaredMethod(
                        "outboundInvoicePdfPath", String.class, String.class);
        method.setAccessible(true);

        Path resolved = (Path) method.invoke(null, "1", "567");

        Path base = Configuration.outboundInvoicePath().toAbsolutePath().normalize();
        assertEquals(base.resolve("152567.pdf").normalize(), resolved);
    }

    @Test
    @DisplayName("PDF/A conversion writes a sibling pdfa.pdf when no target is given")
    void should_write_a_pdfa_sibling_when_the_target_is_missing() throws Exception {
        var source = temp.resolve("input.pdf");
        Files.copy(Path.of("server/src/test/resources/EmptyPDF.pdf"), source);

        var written = new Domain().convertPdfToPdfA(source, null);

        assertEquals(temp.resolve("input.pdfa.pdf"), written);
        assertTrue(PdfUtils.isPdfA3(written));
    }
}
