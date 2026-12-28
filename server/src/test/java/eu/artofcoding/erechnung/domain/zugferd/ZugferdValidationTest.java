package eu.artofcoding.erechnung.domain.zugferd;

// id: ADR-0002

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import eu.artofcoding.erechnung.domain.InvoiceException;
import eu.artofcoding.erechnung.domain.invoice.InvoiceJson;
import eu.artofcoding.erechnung.domain.invoice.InvoiceJsonTest;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ZugferdValidationTest {

  @TempDir Path tempDir;

  @Test
  @DisplayName("rejects a PDF that has no ZUGFeRD XML")
  void should_reject_when_pdf_has_no_invoice_xml() throws Exception {
    var pdf = Path.of(getClass().getResource("/EmptyPDF.pdf").toURI());

    var error = assertThrows(InvoiceException.class, () -> ZugferdValidation.assertValid(pdf));

    assertTrue(error.getMessage().contains("validation failed"));
    assertFalse(error.getMessage().contains(pdf.getParent().toString()), error.getMessage());
  }

  @Test
  @DisplayName("accepts the Factur-X XML generated from the sample invoice")
  void should_accept_when_xml_matches_en16931() throws Exception {
    var xml = tempDir.resolve("invoice.xml");
    Files.write(xml, TemplateZugferdExporter.xml(InvoiceJson.read(InvoiceJsonTest.sample())));

    ZugferdValidation.assertValid(xml);
  }
}
