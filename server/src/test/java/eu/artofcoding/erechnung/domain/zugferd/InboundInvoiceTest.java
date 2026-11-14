package eu.artofcoding.erechnung.domain.zugferd;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertFalse;

class InboundInvoiceTest {

    @Test
    @DisplayName("A PDF without ZUGFeRD data fails the check")
    void should_fail_check_when_pdf_has_no_invoice() {
        var outcome = new InboundInvoice(Path.of("server/src/test/resources/EmptyPDF.pdf")).checkZugferdInvoice();
        assertFalse(outcome.valid());
    }

}
