package eu.artofcoding.erechnung.domain.impl;

import eu.artofcoding.erechnung.domain.support.Configuration;
import eu.artofcoding.erechnung.domain.support.PdfUtils;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DomainTest {

    @TempDir
    Path tempDir;

    @Test
    @DisplayName("an invoice id that is not alphanumeric is rejected")
    void should_reject_the_invoice_id_when_it_is_not_alphanumeric() throws Exception {
        Method method = Domain.class.getDeclaredMethod("outboundInvoicePdfPath", String.class);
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
            InvocationTargetException exception = assertThrows(InvocationTargetException.class, () -> {
                method.invoke(null, input);
            });
            assertEquals(IllegalArgumentException.class, exception.getCause().getClass());
            assertEquals("Invalid invoiceId: Potential path traversal attempt", exception.getCause().getMessage());
        }
    }

    @Test
    @DisplayName("the outbound PDF stays inside the configured invoice directory")
    void should_resolve_the_outbound_pdf_when_the_invoice_id_is_alphanumeric() throws Exception {
        Method method = Domain.class.getDeclaredMethod("outboundInvoicePdfPath", String.class);
        method.setAccessible(true);

        Path resolved = (Path) method.invoke(null, "567");

        Path base = Configuration.outboundInvoicePath().toAbsolutePath().normalize();
        assertEquals(base.resolve("152567.pdf").normalize(), resolved);
    }

    @Test
    @DisplayName("PDF/A conversion writes a sibling pdfa.pdf when no target is given")
    void should_write_a_pdfa_sibling_when_the_target_is_missing() throws Exception {
        var source = tempDir.resolve("input.pdf");
        Files.copy(Path.of("src/test/resources/EmptyPDF.pdf"), source);

        new Domain().convertPdfToPdfA(source, null);

        assertTrue(PdfUtils.isPdfA3(tempDir.resolve("input.pdfa.pdf")));
    }

}
