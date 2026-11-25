package eu.artofcoding.erechnung.domain.invoice;

// id: ADR-0009

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import eu.artofcoding.erechnung.domain.InvoiceException;
import java.math.BigDecimal;
import java.net.URISyntaxException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

public class InvoiceJsonTest {

    @Test
    @DisplayName("reads buyer, seller, lines, dates, and totals from JSON")
    void should_read_invoice_when_json_matches_excel_fields() throws Exception {
        var invoice = InvoiceJson.read(sample());

        assertEquals("RE-100", invoice.invoiceNumber());
        assertEquals(LocalDate.parse("2026-03-01"), invoice.issueDate());
        assertEquals(LocalDate.parse("2026-02-01"), invoice.deliveryPeriodStart());
        assertEquals(LocalDate.parse("2026-02-28"), invoice.deliveryPeriodEnd());
        assertEquals(LocalDate.parse("2026-03-15"), invoice.dueDate());
        assertEquals("EUR", invoice.currency());
        assertEquals("Muster GmbH", invoice.seller().name());
        assertEquals("DE136695976", invoice.seller().vatId());
        assertEquals("DE89370400440532013000", invoice.seller().iban());
        assertEquals("Kunde GmbH", invoice.buyer().name());
        assertEquals("K-100", invoice.buyer().id());
        assertEquals(1, invoice.lines().size());
        assertEquals(new BigDecimal("200.00"), invoice.totals().net());
        assertEquals(new BigDecimal("38.00"), invoice.totals().tax());
        assertEquals(new BigDecimal("238.00"), invoice.totals().gross());
        assertEquals("RE-100", invoice.fields().get(TemplateFields.INVOICE_NUMBER));
        assertEquals("238.00", invoice.fields().get(TemplateFields.GROSS_TOTAL));
    }

    @Test
    @DisplayName("rejects header totals that disagree with the lines")
    void should_reject_when_totals_do_not_match_lines() throws Exception {
        var json = Files.readString(sample()).replace("\"gross\": 238.00", "\"gross\": 1.00");

        var error = assertThrows(InvoiceException.class, () -> InvoiceJson.read(json));

        assertTrue(error.getMessage().contains("do not match"));
    }

    @Test
    @DisplayName("rejects a JSON object that omits the invoice number")
    void should_reject_when_required_field_missing() throws Exception {
        var json = Files.readString(sample()).replace("\"invoiceNumber\": \"RE-100\",", "");

        var error = assertThrows(InvoiceException.class, () -> InvoiceJson.read(json));

        assertTrue(error.getMessage().contains("invoiceNumber"));
    }

    @Test
    @DisplayName("rejects dates that are not ISO-8601")
    void should_reject_when_date_is_not_iso() throws Exception {
        var json = Files.readString(sample()).replace("2026-03-01", "01.03.2026");

        var error = assertThrows(InvoiceException.class, () -> InvoiceJson.read(json));

        assertTrue(error.getMessage().contains("yyyy-MM-dd"));
    }

    @Test
    @DisplayName("rejects a delivery period that ends before it starts")
    void should_reject_when_delivery_period_is_reversed() throws Exception {
        var json = Files.readString(sample()).replace("2026-02-28", "2026-01-01");

        var error = assertThrows(InvoiceException.class, () -> InvoiceJson.read(json));

        assertTrue(error.getMessage().contains("deliveryPeriodStart"));
    }

    @Test
    @DisplayName("defaults the currency to EUR when the JSON omits it")
    void should_default_currency_to_eur_when_currency_omitted() throws Exception {
        var json = Files.readString(sample()).replace("\"currency\": \"EUR\",", "");

        var invoice = InvoiceJson.read(json);

        assertEquals("EUR", invoice.currency());
    }

    @Test
    @DisplayName("sums tax per VAT rate")
    void should_calculate_tax_per_rate_when_lines_use_several_rates() {
        var invoice =
                invoiceWith(
                        List.of(
                                new InvoiceLine(
                                        BigDecimal.ONE,
                                        "A",
                                        "",
                                        new BigDecimal("100.00"),
                                        new BigDecimal("19")),
                                new InvoiceLine(
                                        BigDecimal.ONE,
                                        "B",
                                        "",
                                        new BigDecimal("100.00"),
                                        new BigDecimal("7"))));

        assertEquals(new BigDecimal("200.00"), invoice.totals().net());
        assertEquals(new BigDecimal("26.00"), invoice.totals().tax());
        assertEquals(new BigDecimal("226.00"), invoice.totals().gross());
    }

    @Test
    @DisplayName("rounds header tax on the rate total rather than on each line")
    void should_calculate_group_tax_when_per_line_rounding_differs() {
        var line =
                new InvoiceLine(
                        BigDecimal.ONE, "A", "", new BigDecimal("0.01"), new BigDecimal("19"));
        var invoice = invoiceWith(List.of(line, line, line));

        assertEquals(new BigDecimal("0.00"), line.taxAmount(false));
        assertEquals(new BigDecimal("0.03"), invoice.totals().net());
        assertEquals(new BigDecimal("0.01"), invoice.totals().tax());
        assertEquals(new BigDecimal("0.04"), invoice.totals().gross());
    }

    @Test
    @DisplayName("keeps a sub-cent unit price and rounds the line net to cents")
    void should_keep_subcent_unit_price_when_line_net_is_rounded_to_cents() {
        var line =
                new InvoiceLine(
                        new BigDecimal("1000"),
                        "Pieces",
                        "",
                        new BigDecimal("0.125"),
                        new BigDecimal("19"));
        var invoice = invoiceWith(List.of(line));

        assertEquals("0.125", line.unitPrice().toPlainString());
        assertEquals(new BigDecimal("125.00"), line.netAmount());
        assertEquals("0.125", invoice.lineFields().getFirst().get(TemplateFields.LINE_UNIT_PRICE));
        assertEquals("125.00", invoice.lineFields().getFirst().get(TemplateFields.LINE_NET));
    }

    @Test
    @DisplayName("accepts a small business that has a tax id and no VAT id")
    void should_accept_small_business_when_vat_id_is_absent() throws Exception {
        var json =
                withoutTotals(Files.readString(sample()))
                        .replace("\"smallBusiness\": false", "\"smallBusiness\": true")
                        .replace("\"vatId\": \"DE136695976\",", "");

        var invoice = InvoiceJson.read(json);

        assertNull(invoice.seller().vatId());
        assertTrue(invoice.seller().smallBusiness());
        assertEquals("12/345/67890", invoice.seller().taxId());
        assertEquals(new BigDecimal("0.00"), invoice.totals().tax());
        assertEquals(new BigDecimal("200.00"), invoice.totals().gross());
    }

    @Test
    @DisplayName("rejects a seller that is not a small business when the VAT id is missing")
    void should_reject_when_vat_id_is_absent_and_seller_is_not_small_business() throws Exception {
        var json = Files.readString(sample()).replace("\"vatId\": \"DE136695976\",", "");

        var error = assertThrows(InvoiceException.class, () -> InvoiceJson.read(json));

        assertTrue(error.getMessage().contains("vatId"), error.getMessage());
    }

    @Test
    @DisplayName("exports zero VAT for a small-business seller")
    void should_export_zero_tax_when_seller_is_small_business() {
        var seller =
                new Seller(
                        "Muster GmbH",
                        "Hauptstrasse 1",
                        "10115",
                        "Berlin",
                        "DE",
                        "Max Mustermann",
                        "12/345/67890",
                        "DE136695976",
                        "DE89370400440532013000",
                        "COBADEFFXXX",
                        true);
        var invoice =
                new InvoiceDescription(
                        "RE-19",
                        LocalDate.parse("2026-03-01"),
                        LocalDate.parse("2026-03-01"),
                        LocalDate.parse("2026-03-01"),
                        LocalDate.parse("2026-03-15"),
                        "EUR",
                        seller,
                        buyer(),
                        List.of(
                                new InvoiceLine(
                                        BigDecimal.ONE,
                                        "A",
                                        "",
                                        new BigDecimal("100.00"),
                                        new BigDecimal("19"))),
                        null);

        assertEquals(new BigDecimal("0.00"), invoice.totals().tax());
        assertEquals(new BigDecimal("100.00"), invoice.totals().gross());
        assertEquals("0", invoice.lineFields().getFirst().get(TemplateFields.LINE_VAT_PERCENT));
    }

    private static InvoiceDescription invoiceWith(List<InvoiceLine> lines) {
        return new InvoiceDescription(
                "RE-1",
                LocalDate.parse("2026-03-01"),
                LocalDate.parse("2026-02-01"),
                LocalDate.parse("2026-02-28"),
                LocalDate.parse("2026-03-15"),
                "EUR",
                seller(),
                buyer(),
                lines,
                null);
    }

    private static Seller seller() {
        return new Seller(
                "Muster GmbH",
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
        return new Buyer(
                "K-100",
                "Kunde GmbH",
                "Nebenweg 2",
                "20095",
                "Hamburg",
                "DE",
                "Erika Beispiel",
                "erika@example.com");
    }

    private static String withoutTotals(String json) {
        return json.replace(
                """
                ,
                  "totals": {
                    "net": 200.00,
                    "tax": 38.00,
                    "gross": 238.00
                  }\
                """,
                "");
    }

    public static Path sample() throws URISyntaxException {
        return Path.of(InvoiceJsonTest.class.getResource("/invoice/sample-invoice.json").toURI());
    }
}
