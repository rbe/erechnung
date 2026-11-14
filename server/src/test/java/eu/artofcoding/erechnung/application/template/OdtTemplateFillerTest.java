package eu.artofcoding.erechnung.application.template;

import eu.artofcoding.erechnung.domain.InvoiceException;
import eu.artofcoding.erechnung.domain.invoice.Buyer;
import eu.artofcoding.erechnung.domain.invoice.InvoiceDescription;
import eu.artofcoding.erechnung.domain.invoice.InvoiceJson;
import eu.artofcoding.erechnung.domain.invoice.InvoiceJsonTest;
import eu.artofcoding.erechnung.domain.invoice.InvoiceLine;
import eu.artofcoding.erechnung.domain.invoice.Seller;
import eu.artofcoding.erechnung.domain.invoice.TemplateFields;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class OdtTemplateFillerTest {

    @TempDir
    Path tempDir;

    @Test
    @DisplayName("replaces scalar placeholders and keeps the ODT mimetype stored")
    void should_replace_placeholders_when_template_has_one_line_row() throws Exception {
        var template = tempDir.resolve("template.odt");
        var filled = tempDir.resolve("filled.odt");
        SampleOdt.write(template);

        OdtTemplateFiller.fill(template, InvoiceJson.read(InvoiceJsonTest.sample()), filled);

        try (var zip = new ZipFile(filled.toFile())) {
            var mimetype = zip.getEntry("mimetype");
            assertEquals(ZipEntry.STORED, mimetype.getMethod());
            var content = content(zip);
            assertTrue(content.contains("RE-100"));
            assertTrue(content.contains("Muster GmbH"));
            assertTrue(content.contains("Kunde GmbH"));
            assertTrue(content.contains("238.00"));
            assertTrue(content.contains("Beratung"));
            assertFalse(content.contains(TemplateFields.placeholder(TemplateFields.INVOICE_NUMBER)));
            assertFalse(content.contains(TemplateFields.placeholder(TemplateFields.LINE_NAME)));
        }
    }

    @Test
    @DisplayName("repeats the template table row for every invoice line")
    void should_repeat_row_when_invoice_has_two_lines() throws Exception {
        var template = tempDir.resolve("template.odt");
        var filled = tempDir.resolve("filled.odt");
        SampleOdt.write(template);
        var invoice = new InvoiceDescription("RE-2", LocalDate.parse("2026-03-01"),
                LocalDate.parse("2026-02-01"), LocalDate.parse("2026-02-28"), LocalDate.parse("2026-03-15"),
                "EUR", seller(), buyer(),
                List.of(
                        new InvoiceLine(BigDecimal.ONE, "Beratung", "", new BigDecimal("100.00"), new BigDecimal("19")),
                        new InvoiceLine(new BigDecimal("3"), "Workshop", "", new BigDecimal("50.00"), new BigDecimal("19"))),
                null);

        OdtTemplateFiller.fill(template, invoice, filled);

        try (var zip = new ZipFile(filled.toFile())) {
            var content = content(zip);
            assertTrue(content.contains("Beratung"));
            assertTrue(content.contains("Workshop"));
            assertEquals(2, count(content, "<table:table-row"));
        }
    }

    @Test
    @DisplayName("escapes XML metacharacters in invoice text")
    void should_escape_xml_when_text_contains_markup() throws Exception {
        var template = tempDir.resolve("template.odt");
        var filled = tempDir.resolve("filled.odt");
        SampleOdt.write(template);
        var buyer = new Buyer("K-100", "A & B <GmbH>", "Nebenweg 2", "20095", "Hamburg", "DE",
                "Erika Beispiel", "erika@example.com");
        var invoice = new InvoiceDescription("RE-3", LocalDate.parse("2026-03-01"),
                LocalDate.parse("2026-02-01"), LocalDate.parse("2026-02-28"), LocalDate.parse("2026-03-15"),
                "EUR", seller(), buyer,
                List.of(new InvoiceLine(BigDecimal.ONE, "Beratung", "", new BigDecimal("100.00"), new BigDecimal("19"))),
                null);

        OdtTemplateFiller.fill(template, invoice, filled);

        try (var zip = new ZipFile(filled.toFile())) {
            var content = content(zip);
            assertTrue(content.contains("A &amp; B &lt;GmbH&gt;"));
            assertFalse(content.contains("A & B"));
        }
    }

    @Test
    @DisplayName("rejects line placeholders that are not in a table row")
    void should_reject_when_line_placeholder_is_outside_a_table_row() throws Exception {
        var template = tempDir.resolve("template.odt");
        var filled = tempDir.resolve("filled.odt");
        SampleOdt.write(template, """
                <?xml version="1.0" encoding="UTF-8"?>
                <office:document-content xmlns:office="urn:oasis:names:tc:opendocument:xmlns:office:1.0" xmlns:text="urn:oasis:names:tc:opendocument:xmlns:text:1.0" office:version="1.3">
                  <office:body>
                    <office:text>
                      <text:p>${line.name}</text:p>
                    </office:text>
                  </office:body>
                </office:document-content>
                """);

        var error = assertThrows(InvoiceException.class,
                () -> OdtTemplateFiller.fill(template, InvoiceJson.read(InvoiceJsonTest.sample()), filled));

        assertTrue(error.getMessage().contains("table:table-row"));
    }

    private static String content(ZipFile zip) throws Exception {
        try (var input = zip.getInputStream(zip.getEntry("content.xml"))) {
            return new String(input.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private static int count(String text, String token) {
        var count = 0;
        var from = 0;
        while (true) {
            var found = text.indexOf(token, from);
            if (found < 0) {
                return count;
            }
            count++;
            from = found + token.length();
        }
    }

    private static Seller seller() {
        return new Seller("Muster GmbH", "Hauptstrasse 1", "10115", "Berlin", "DE",
                "Max Mustermann", "12/345/67890", "DE136695976", "DE89370400440532013000", "COBADEFFXXX", false);
    }

    private static Buyer buyer() {
        return new Buyer("K-100", "Kunde GmbH", "Nebenweg 2", "20095", "Hamburg", "DE",
                "Erika Beispiel", "erika@example.com");
    }

}
