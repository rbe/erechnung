package eu.artofcoding.erechnung.domain.zugferd;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class InboundInvoiceTest {

    @TempDir
    Path tempDir;

    @Test
    @DisplayName("A PDF without ZUGFeRD data fails the check")
    void should_fail_check_when_pdf_has_no_invoice() {
        var outcome = new InboundInvoice(Path.of("src/test/resources/EmptyPDF.pdf")).checkZugferdInvoice();
        assertFalse(outcome.valid());
    }

    @Test
    @DisplayName("extract writes the embedded invoice XML beside the ZUGFeRD PDF")
    void should_write_sibling_xml_when_the_pdf_contains_zugferd() throws Exception {
        var pdf = tempDir.resolve("152567.zugferd.pdf");
        Files.copy(Path.of("src/test/resources/invoice-pdfs/152567.zugferd.pdf"), pdf);

        assertTrue(new InboundInvoice(pdf).extractZugferdXml());

        var xml = Files.readString(tempDir.resolve("152567.zugferd.zugferd.xml"));
        assertTrue(xml.contains("CrossIndustryInvoice"));
    }

}
