package eu.artofcoding.erechnung.domain.zugferd;

// id: ADR-0002
// id: ADR-0003

import static eu.artofcoding.erechnung.domain.data.ExcelColumns.LEISTUNGSZEITRAUM_ENDE;
import static eu.artofcoding.erechnung.domain.data.ExcelColumns.LEISTUNGSZEITRAUM_START;
import static eu.artofcoding.erechnung.domain.data.ExcelColumns.RECHNUNGSDATUM;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class ExcelInvoiceValidationTest {

    @Test
    @DisplayName("a blank workbook date is a domain error")
    void should_reject_when_workbook_date_is_blank() {
        var error =
                assertThrows(
                        IllegalArgumentException.class,
                        () -> ZugferdConverter.parseIsoDate(" ", RECHNUNGSDATUM));

        assertTrue(error.getMessage().contains("RECHNUNGSDATUM is empty"), error.getMessage());
        assertNull(error.getCause());
    }

    @Test
    @DisplayName("a non-ISO workbook date is a domain error")
    void should_reject_when_workbook_date_is_not_iso() {
        var error =
                assertThrows(
                        IllegalArgumentException.class,
                        () -> ZugferdConverter.parseIsoDate("01.02.2025", LEISTUNGSZEITRAUM_START));

        assertTrue(error.getMessage().contains("yyyy-MM-dd"), error.getMessage());
        assertInstanceOf(DateTimeParseException.class, error.getCause());
    }

    @Test
    @DisplayName("a service period that ends before it starts is rejected")
    void should_reject_when_service_period_ends_before_it_starts() {
        var error =
                assertThrows(
                        IllegalArgumentException.class,
                        () ->
                                OutboundInvoice.requireServicePeriod(
                                        LocalDate.of(2025, 2, 10), LocalDate.of(2025, 2, 1)));

        assertTrue(error.getMessage().contains(LEISTUNGSZEITRAUM_START), error.getMessage());
        assertTrue(error.getMessage().contains(LEISTUNGSZEITRAUM_ENDE), error.getMessage());
    }

    @Test
    @DisplayName("a line quantity of zero is rejected")
    void should_reject_when_line_quantity_is_not_positive() {
        var error =
                assertThrows(
                        IllegalArgumentException.class,
                        () ->
                                OutboundInvoice.requireLineAmounts(
                                        BigDecimal.ZERO, BigDecimal.ONE, new BigDecimal("19")));

        assertTrue(error.getMessage().contains("ANZAHL"), error.getMessage());
    }

    @Test
    @DisplayName("a negative unit price is rejected")
    void should_reject_when_unit_price_is_negative() {
        var error =
                assertThrows(
                        IllegalArgumentException.class,
                        () ->
                                OutboundInvoice.requireLineAmounts(
                                        BigDecimal.ONE, new BigDecimal("-0.01"), BigDecimal.ZERO));

        assertTrue(error.getMessage().contains("EINZELPREIS"), error.getMessage());
    }

    @Test
    @DisplayName("a VAT rate outside 0 to 100 is rejected")
    void should_reject_when_vat_percent_is_out_of_range() {
        var error =
                assertThrows(
                        IllegalArgumentException.class,
                        () ->
                                OutboundInvoice.requireLineAmounts(
                                        BigDecimal.ONE, BigDecimal.ONE, new BigDecimal("101")));

        assertTrue(error.getMessage().contains("MWST"), error.getMessage());
    }

    @Test
    @DisplayName("a zero unit price and a 100 percent VAT rate are accepted")
    void should_accept_line_amounts_when_price_is_zero_and_vat_is_100() {
        OutboundInvoice.requireLineAmounts(
                new BigDecimal("0.5"), BigDecimal.ZERO, new BigDecimal("100"));
    }
}
