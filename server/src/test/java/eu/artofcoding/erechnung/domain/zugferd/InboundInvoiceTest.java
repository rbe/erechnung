package eu.artofcoding.erechnung.domain.zugferd;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class InboundInvoiceTest {

    @Test
    @DisplayName("the checked-in sample invoice passes EN 16931")
    void should_pass_check_when_sample_zugferd_pdf_is_read() {
        var outcome = new InboundInvoice(Path.of("server/src/test/resources/invoice-pdfs/152567.zugferd.pdf")).checkZugferdInvoice();

        assertTrue(outcome.valid(), outcome.report());
    }

    @Test
    @DisplayName("A PDF without ZUGFeRD data fails the check")
    void should_fail_check_when_pdf_has_no_invoice() {
        var outcome = new InboundInvoice(Path.of("server/src/test/resources/EmptyPDF.pdf")).checkZugferdInvoice();
        assertFalse(outcome.valid());
    }

    @Test
    @DisplayName("a missing invoice path is not treated as an invalid invoice")
    void should_reject_when_invoice_pdf_is_missing() {
        var missing = Path.of("server/src/test/resources/invoice-pdfs/does-not-exist.pdf");

        var check = assertThrows(IllegalArgumentException.class, () -> new InboundInvoice(missing).checkZugferdInvoice());
        var extract = assertThrows(IllegalArgumentException.class, () -> new InboundInvoice(missing).extractZugferdXml());

        assertTrue(check.getMessage().contains("not found"));
        assertTrue(extract.getMessage().contains("not found"));
    }

    @Test
    @DisplayName("a null invoice path is rejected")
    void should_reject_when_invoice_pdf_is_null() {
        var error = assertThrows(IllegalArgumentException.class, () -> new InboundInvoice(null));

        assertTrue(error.getMessage().contains("required"));
    }

}
