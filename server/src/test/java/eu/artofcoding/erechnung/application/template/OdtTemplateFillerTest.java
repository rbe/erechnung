package eu.artofcoding.erechnung.application.template;

// id: ADR-0009

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import eu.artofcoding.erechnung.domain.InvoiceException;
import eu.artofcoding.erechnung.domain.invoice.Buyer;
import eu.artofcoding.erechnung.domain.invoice.InvoiceDescription;
import eu.artofcoding.erechnung.domain.invoice.InvoiceJson;
import eu.artofcoding.erechnung.domain.invoice.InvoiceJsonTest;
import eu.artofcoding.erechnung.domain.invoice.InvoiceLine;
import eu.artofcoding.erechnung.domain.invoice.Seller;
import eu.artofcoding.erechnung.domain.invoice.TemplateFields;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

class OdtTemplateFillerTest {

    @TempDir Path tempDir;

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
            assertFalse(
                    content.contains(TemplateFields.placeholder(TemplateFields.INVOICE_NUMBER)));
            assertFalse(content.contains(TemplateFields.placeholder(TemplateFields.LINE_NAME)));
        }
    }

    @Test
    @DisplayName("repeats the template table row for every invoice line")
    void should_repeat_row_when_invoice_has_two_lines() throws Exception {
        var template = tempDir.resolve("template.odt");
        var filled = tempDir.resolve("filled.odt");
        SampleOdt.write(template);
        var invoice =
                new InvoiceDescription(
                        "RE-2",
                        LocalDate.parse("2026-03-01"),
                        LocalDate.parse("2026-02-01"),
                        LocalDate.parse("2026-02-28"),
                        LocalDate.parse("2026-03-15"),
                        "EUR",
                        seller(),
                        buyer(),
                        List.of(
                                new InvoiceLine(
                                        BigDecimal.ONE,
                                        "Beratung",
                                        "",
                                        new BigDecimal("100.00"),
                                        new BigDecimal("19")),
                                new InvoiceLine(
                                        new BigDecimal("3"),
                                        "Workshop",
                                        "",
                                        new BigDecimal("50.00"),
                                        new BigDecimal("19"))),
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
        var buyer =
                new Buyer(
                        "K-100",
                        "A & B <GmbH>",
                        "Nebenweg 2",
                        "20095",
                        "Hamburg",
                        "DE",
                        "Erika Beispiel",
                        "erika@example.com");
        var invoice =
                new InvoiceDescription(
                        "RE-3",
                        LocalDate.parse("2026-03-01"),
                        LocalDate.parse("2026-02-01"),
                        LocalDate.parse("2026-02-28"),
                        LocalDate.parse("2026-03-15"),
                        "EUR",
                        seller(),
                        buyer,
                        List.of(
                                new InvoiceLine(
                                        BigDecimal.ONE,
                                        "Beratung",
                                        "",
                                        new BigDecimal("100.00"),
                                        new BigDecimal("19"))),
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
        SampleOdt.write(
                template,
                """
                <?xml version="1.0" encoding="UTF-8"?>
                <office:document-content xmlns:office="urn:oasis:names:tc:opendocument:xmlns:office:1.0" xmlns:text="urn:oasis:names:tc:opendocument:xmlns:text:1.0" office:version="1.3">
                  <office:body>
                    <office:text>
                      <text:p>${line.name}</text:p>
                    </office:text>
                  </office:body>
                </office:document-content>
                """);

        var error =
                assertThrows(
                        InvoiceException.class,
                        () ->
                                OdtTemplateFiller.fill(
                                        template,
                                        InvoiceJson.read(InvoiceJsonTest.sample()),
                                        filled));

        assertTrue(error.getMessage().contains("table:table-row"));
    }

    @Test
    @DisplayName("does not expand a placeholder that appears inside a field value")
    void should_keep_placeholder_text_when_field_value_contains_a_placeholder() throws Exception {
        var template = tempDir.resolve("template.odt");
        var filled = tempDir.resolve("filled.odt");
        SampleOdt.write(template);
        var invoice =
                invoice(
                        sellerNamed("Shop & Co ${grossTotal}"),
                        buyer(),
                        List.of(
                                new InvoiceLine(
                                        BigDecimal.ONE,
                                        "Beratung",
                                        "",
                                        new BigDecimal("100.00"),
                                        new BigDecimal("19"))));

        OdtTemplateFiller.fill(template, invoice, filled);

        try (var zip = new ZipFile(filled.toFile())) {
            var content = content(zip);
            assertTrue(content.contains("Shop &amp; Co ${grossTotal}"));
            assertTrue(content.contains("119.00"));
            assertFalse(content.contains("Shop &amp; Co 119.00"));
        }
    }

    @Test
    @DisplayName("does not expand a placeholder that appears inside a line value")
    void should_keep_placeholder_text_when_line_value_contains_a_placeholder() throws Exception {
        var template = tempDir.resolve("template.odt");
        var filled = tempDir.resolve("filled.odt");
        SampleOdt.write(
                template,
                document(
                        """
                        <text:p>${seller.iban}</text:p>
                        <table:table>
                          <table:table-row>
                            <table:table-cell><text:p>${line.description}</text:p></table:table-cell>
                          </table:table-row>
                        </table:table>
                        <text:p>${grossTotal}</text:p>
                        """));
        var invoice =
                invoice(
                        seller(),
                        buyer(),
                        List.of(
                                new InvoiceLine(
                                        BigDecimal.ONE,
                                        "Beratung",
                                        "Fee & ${seller.iban}",
                                        new BigDecimal("100.00"),
                                        new BigDecimal("19"))));

        OdtTemplateFiller.fill(template, invoice, filled);

        try (var zip = new ZipFile(filled.toFile())) {
            var content = content(zip);
            assertTrue(content.contains("Fee &amp; ${seller.iban}"));
            assertTrue(content.contains("DE89370400440532013000"));
            assertTrue(content.contains("119.00"));
            assertFalse(content.contains("Fee &amp; DE89370400440532013000"));
        }
    }

    @Test
    @DisplayName("keeps a line placeholder typed into a scalar field")
    void should_keep_line_placeholder_text_when_scalar_value_contains_one() throws Exception {
        var template = tempDir.resolve("template.odt");
        var filled = tempDir.resolve("filled.odt");
        SampleOdt.write(template);
        var invoice =
                invoice(
                        sellerNamed("Literal ${line.name}"),
                        buyer(),
                        List.of(
                                new InvoiceLine(
                                        BigDecimal.ONE,
                                        "Beratung",
                                        "",
                                        new BigDecimal("100.00"),
                                        new BigDecimal("19"))));

        OdtTemplateFiller.fill(template, invoice, filled);

        try (var zip = new ZipFile(filled.toFile())) {
            var content = content(zip);
            assertTrue(content.contains("Literal ${line.name}"));
            assertTrue(content.contains("Beratung"));
            assertFalse(content.contains("Literal Beratung"));
        }
    }

    @Test
    @DisplayName("repeats only the inner row when the line placeholder is nested")
    void should_repeat_inner_row_when_line_placeholder_is_in_a_nested_table() throws Exception {
        var template = tempDir.resolve("template.odt");
        var filled = tempDir.resolve("filled.odt");
        SampleOdt.write(
                template,
                document(
                        """
                        <text:p>${invoiceNumber}</text:p>
                        <table:table table:name="Outer">
                          <table:table-row table:style-name="Outer">
                            <table:table-cell>
                              <text:p>OUTER-MARKER</text:p>
                              <table:table table:name="Inner">
                                <table:table-row table:style-name="Inner">
                                  <table:table-cell><text:p>${line.name}</text:p></table:table-cell>
                                </table:table-row>
                              </table:table>
                            </table:table-cell>
                          </table:table-row>
                        </table:table>
                        """));

        OdtTemplateFiller.fill(template, twoLines(), filled);

        try (var zip = new ZipFile(filled.toFile())) {
            var content = content(zip);
            assertEquals(1, count(content, "OUTER-MARKER"));
            assertTrue(content.contains("Alpha"));
            assertTrue(content.contains("Beta"));
            assertEquals(3, count(content, "<table:table-row"));
            assertEquals(count(content, "<table:table-row"), count(content, "</table:table-row>"));
            assertTrue(content.contains("RE-9"));
            assertFalse(content.contains("${line."));
        }
    }

    @Test
    @DisplayName("keeps a nested row inside the repeated outer line row")
    void should_keep_nested_row_when_line_placeholder_is_on_the_outer_row() throws Exception {
        var template = tempDir.resolve("template.odt");
        var filled = tempDir.resolve("filled.odt");
        SampleOdt.write(
                template,
                document(
                        """
                        <table:table table:name="Outer">
                          <table:table-row table:style-name="Outer">
                            <table:table-cell><text:p>${line.name}</text:p></table:table-cell>
                            <table:table-cell>
                              <table:table table:name="Inner">
                                <table:table-row table:style-name="Inner">
                                  <table:table-cell><text:p>NESTED-CELL</text:p></table:table-cell>
                                </table:table-row>
                              </table:table>
                            </table:table-cell>
                          </table:table-row>
                        </table:table>
                        """));

        OdtTemplateFiller.fill(template, twoLines(), filled);

        try (var zip = new ZipFile(filled.toFile())) {
            var content = content(zip);
            assertTrue(content.contains("Alpha"));
            assertTrue(content.contains("Beta"));
            assertEquals(2, count(content, "NESTED-CELL"));
            assertEquals(4, count(content, "<table:table-row"));
            assertEquals(count(content, "<table:table-row"), count(content, "</table:table-row>"));
            assertFalse(content.contains("${line."));
        }
    }

    @Test
    @DisplayName("rejects one line placeholder divided between two table rows")
    void should_reject_when_a_line_placeholder_is_divided_between_two_rows() throws Exception {
        var template = tempDir.resolve("template.odt");
        var filled = tempDir.resolve("filled.odt");
        SampleOdt.write(
                template,
                document(
                        """
                        <table:table>
                          <table:table-row>
                            <table:table-cell><text:p>${line.</text:p></table:table-cell>
                          </table:table-row>
                          <table:table-row>
                            <table:table-cell><text:p>name}</text:p></table:table-cell>
                          </table:table-row>
                        </table:table>
                        """));

        var error =
                assertThrows(
                        InvoiceException.class,
                        () -> OdtTemplateFiller.fill(template, twoLines(), filled));

        assertTrue(error.getMessage().contains("table:table-row"));
    }

    @Test
    @DisplayName("rejects line placeholders that are split across two table rows")
    void should_reject_when_line_placeholders_are_split_across_two_rows() throws Exception {
        var template = tempDir.resolve("template.odt");
        var filled = tempDir.resolve("filled.odt");
        SampleOdt.write(
                template,
                document(
                        """
                        <table:table>
                          <table:table-row>
                            <table:table-cell><text:p>${line.name}</text:p></table:table-cell>
                          </table:table-row>
                          <table:table-row>
                            <table:table-cell><text:p>${line.quantity}</text:p></table:table-cell>
                          </table:table-row>
                        </table:table>
                        """));

        var error =
                assertThrows(
                        InvoiceException.class,
                        () -> OdtTemplateFiller.fill(template, twoLines(), filled));

        assertTrue(error.getMessage().contains("table:table-row"));
    }

    @Test
    @DisplayName("escapes an apostrophe in invoice text")
    void should_escape_apostrophe_when_text_contains_one() throws Exception {
        var template = tempDir.resolve("template.odt");
        var filled = tempDir.resolve("filled.odt");
        SampleOdt.write(template);
        var invoice =
                invoice(
                        seller(),
                        named("O'Brien"),
                        List.of(
                                new InvoiceLine(
                                        BigDecimal.ONE,
                                        "Beratung",
                                        "",
                                        new BigDecimal("100.00"),
                                        new BigDecimal("19"))));

        OdtTemplateFiller.fill(template, invoice, filled);

        try (var zip = new ZipFile(filled.toFile())) {
            var content = content(zip);
            assertTrue(content.contains("O&apos;Brien"));
            assertFalse(content.contains("O'Brien"));
            assertFalse(content.contains("&amp;apos;"));
        }
    }

    @Test
    @DisplayName("escapes a quotation mark in invoice text")
    void should_escape_quotation_mark_when_text_contains_one() throws Exception {
        var template = tempDir.resolve("template.odt");
        var filled = tempDir.resolve("filled.odt");
        SampleOdt.write(template);
        var invoice =
                invoice(
                        seller(),
                        named("Say \"Hi\""),
                        List.of(
                                new InvoiceLine(
                                        BigDecimal.ONE,
                                        "Beratung",
                                        "",
                                        new BigDecimal("100.00"),
                                        new BigDecimal("19"))));

        OdtTemplateFiller.fill(template, invoice, filled);

        try (var zip = new ZipFile(filled.toFile())) {
            var content = content(zip);
            assertTrue(content.contains("Say &quot;Hi&quot;"));
            assertFalse(content.contains("Say \"Hi\""));
        }
    }

    @ParameterizedTest(name = "code point {0}")
    @MethodSource("xmlControlCharacters")
    @DisplayName("rejects invoice text that contains an XML 1.0 control character")
    void should_reject_when_text_contains_an_xml_control_character(int codePoint) throws Exception {
        var template = tempDir.resolve("template-" + codePoint + ".odt");
        var filled = tempDir.resolve("filled-" + codePoint + ".odt");
        SampleOdt.write(template);
        var name = "A" + Character.toString(codePoint) + "B";
        var invoice =
                invoice(
                        seller(),
                        named(name),
                        List.of(
                                new InvoiceLine(
                                        BigDecimal.ONE,
                                        "Beratung",
                                        "",
                                        new BigDecimal("100.00"),
                                        new BigDecimal("19"))));

        var error =
                assertThrows(
                        InvoiceException.class,
                        () -> OdtTemplateFiller.fill(template, invoice, filled));

        assertTrue(error.getMessage().contains("not allowed in XML"));
    }

    @Test
    @DisplayName("keeps tab, newline, and carriage return in invoice text")
    void should_keep_tab_newline_and_carriage_return_when_text_contains_them() throws Exception {
        var template = tempDir.resolve("template.odt");
        var filled = tempDir.resolve("filled.odt");
        SampleOdt.write(
                template,
                document(
                        """
                        <table:table>
                          <table:table-row>
                            <table:table-cell><text:p>${line.description}</text:p></table:table-cell>
                          </table:table-row>
                        </table:table>
                        """));
        var invoice =
                invoice(
                        seller(),
                        buyer(),
                        List.of(
                                new InvoiceLine(
                                        BigDecimal.ONE,
                                        "Beratung",
                                        "A\tB\nC\rD",
                                        new BigDecimal("100.00"),
                                        new BigDecimal("19"))));

        OdtTemplateFiller.fill(template, invoice, filled);

        try (var zip = new ZipFile(filled.toFile())) {
            assertTrue(content(zip).contains("A\tB\nC\rD"));
        }
    }

    @Test
    @DisplayName("fills the template when the target path is the template itself")
    void should_fill_placeholders_when_target_is_the_template_path() throws Exception {
        var template = tempDir.resolve("template.odt");
        SampleOdt.write(template);

        OdtTemplateFiller.fill(template, InvoiceJson.read(InvoiceJsonTest.sample()), template);

        try (var zip = new ZipFile(template.toFile())) {
            assertEquals(ZipEntry.STORED, zip.getEntry("mimetype").getMethod());
            var content = content(zip);
            assertTrue(content.contains("RE-100"));
            assertFalse(
                    content.contains(TemplateFields.placeholder(TemplateFields.INVOICE_NUMBER)));
        }
    }

    @Test
    @DisplayName("leaves the template unchanged when filling the same path fails")
    void should_leave_template_unchanged_when_same_path_fill_fails() throws Exception {
        var template = tempDir.resolve("template.odt");
        SampleOdt.write(
                template,
                document(
                        """
                        <text:p>${line.name}</text:p>
                        """));
        var before = Files.readAllBytes(template);

        assertThrows(
                InvoiceException.class,
                () ->
                        OdtTemplateFiller.fill(
                                template, InvoiceJson.read(InvoiceJsonTest.sample()), template));

        assertArrayEquals(before, Files.readAllBytes(template));
    }

    private static Stream<Integer> xmlControlCharacters() {
        return Stream.of(0x0, 0x1, 0x8, 0xB, 0xC, 0xE, 0x1F);
    }

    private static String content(ZipFile zip) throws Exception {
        try (var input = zip.getInputStream(zip.getEntry("content.xml"))) {
            return new String(input.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    @Test
    @DisplayName("the example Writer template declares one column per line cell")
    void should_declare_one_column_per_cell_when_example_template_is_read() throws Exception {
        var template = Path.of("examples/invoice-template.odt");
        String content;
        try (var zip = new ZipFile(template.toFile())) {
            content =
                    new String(
                            zip.getInputStream(zip.getEntry("content.xml")).readAllBytes(),
                            StandardCharsets.UTF_8);
        }

        assertEquals(count(content, "<table:table-cell>"), count(content, "<table:table-column/>"));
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

    private static String document(String body) {
        return """
        <?xml version="1.0" encoding="UTF-8"?>
        <office:document-content xmlns:office="urn:oasis:names:tc:opendocument:xmlns:office:1.0" xmlns:text="urn:oasis:names:tc:opendocument:xmlns:text:1.0" xmlns:table="urn:oasis:names:tc:opendocument:xmlns:table:1.0" office:version="1.3">
          <office:body>
            <office:text>
        """
                + body
                + """
                    </office:text>
                  </office:body>
                </office:document-content>
                """;
    }

    private static InvoiceDescription invoice(
            Seller party, Buyer customer, List<InvoiceLine> lines) {
        return new InvoiceDescription(
                "RE-9",
                LocalDate.parse("2026-03-01"),
                LocalDate.parse("2026-02-01"),
                LocalDate.parse("2026-02-28"),
                LocalDate.parse("2026-03-15"),
                "EUR",
                party,
                customer,
                lines,
                null);
    }

    private static InvoiceDescription twoLines() {
        return invoice(
                seller(),
                buyer(),
                List.of(
                        new InvoiceLine(
                                BigDecimal.ONE,
                                "Alpha",
                                "",
                                new BigDecimal("100.00"),
                                new BigDecimal("19")),
                        new InvoiceLine(
                                new BigDecimal("2"),
                                "Beta",
                                "",
                                new BigDecimal("50.00"),
                                new BigDecimal("19"))));
    }

    private static Seller seller() {
        return sellerNamed("Muster GmbH");
    }

    private static Seller sellerNamed(String name) {
        return new Seller(
                name,
                "Hauptstrasse 1",
                "10115",
                "Berlin",
                "DE",
                "Max Mustermann",
                "12/345/67890",
                "DE136695976",
                "DE89370400440532013000",
                "COBADEFFXXX",
                false);
    }

    private static Buyer buyer() {
        return named("Kunde GmbH");
    }

    private static Buyer named(String name) {
        return new Buyer(
                "K-100",
                name,
                "Nebenweg 2",
                "20095",
                "Hamburg",
                "DE",
                "Erika Beispiel",
                "erika@example.com");
    }
}
