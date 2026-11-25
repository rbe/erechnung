package eu.artofcoding.erechnung.domain.data;

// id: ADR-0003

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDate;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class PaymentDueDateTest {

    @Test
    @DisplayName("Easter Sunday matches the Gregorian computus")
    void should_match_known_easter_sundays() {
        assertEquals(LocalDate.of(2024, 3, 31), PaymentDueDate.easterSunday(2024));
        assertEquals(LocalDate.of(2025, 4, 20), PaymentDueDate.easterSunday(2025));
        assertEquals(LocalDate.of(2026, 4, 5), PaymentDueDate.easterSunday(2026));
    }

    @Test
    @DisplayName("Ten calendar days after 9 Feb 2025 stays on 19 Feb")
    void should_keep_due_date_when_it_is_a_business_day() {
        assertEquals(
                LocalDate.of(2025, 2, 19),
                PaymentDueDate.dueDate(LocalDate.of(2025, 2, 9), 10, Bundesland.BE));
    }

    @Test
    @DisplayName("A due date on Labour Day moves to the next business day")
    void should_hop_over_labour_day() {
        assertEquals(
                LocalDate.of(2025, 5, 2),
                PaymentDueDate.dueDate(LocalDate.of(2025, 4, 30), 1, Bundesland.BE));
    }

    @Test
    @DisplayName("A due date on Saturday moves past the weekend")
    void should_hop_over_the_weekend() {
        assertEquals(
                LocalDate.of(2025, 2, 10),
                PaymentDueDate.dueDate(LocalDate.of(2025, 2, 7), 1, Bundesland.BE));
    }

    @Test
    @DisplayName("Christmas 2025 moves past both holidays and the weekend")
    void should_hop_over_christmas_and_the_weekend() {
        assertEquals(
                LocalDate.of(2025, 12, 29),
                PaymentDueDate.dueDate(LocalDate.of(2025, 12, 20), 5, Bundesland.BE));
    }

    @Test
    @DisplayName("Good Friday 2025 moves past Easter Monday")
    void should_hop_over_easter() {
        assertEquals(
                LocalDate.of(2025, 4, 22),
                PaymentDueDate.dueDate(LocalDate.of(2025, 4, 16), 2, Bundesland.BE));
        assertTrue(PaymentDueDate.isPublicHoliday(LocalDate.of(2025, 4, 18), Bundesland.BE));
        assertFalse(PaymentDueDate.isPublicHoliday(LocalDate.of(2025, 4, 22), Bundesland.BE));
    }

    @Test
    @DisplayName("Berlin skips International Women's Day, North Rhine-Westphalia does not")
    void should_hop_over_womens_day_in_berlin_only() {
        assertEquals(
                LocalDate.of(2024, 3, 11),
                PaymentDueDate.dueDate(LocalDate.of(2024, 3, 7), 1, Bundesland.BE));
        assertEquals(
                LocalDate.of(2024, 3, 8),
                PaymentDueDate.dueDate(LocalDate.of(2024, 3, 7), 1, Bundesland.NW));
    }

    @Test
    @DisplayName("North Rhine-Westphalia skips Corpus Christi, Berlin does not")
    void should_hop_over_corpus_christi_in_nrw_only() {
        assertEquals(
                LocalDate.of(2025, 6, 20),
                PaymentDueDate.dueDate(LocalDate.of(2025, 6, 18), 1, Bundesland.NW));
        assertEquals(
                LocalDate.of(2025, 6, 19),
                PaymentDueDate.dueDate(LocalDate.of(2025, 6, 18), 1, Bundesland.BE));
    }

    @Test
    @DisplayName("Saxony skips Buß- und Bettag")
    void should_hop_over_the_day_of_repentance_in_saxony() {
        assertEquals(LocalDate.of(2025, 11, 19), PaymentDueDate.dayOfRepentance(2025));
        assertEquals(
                LocalDate.of(2025, 11, 20),
                PaymentDueDate.dueDate(LocalDate.of(2025, 11, 18), 1, Bundesland.SN));
        assertEquals(
                LocalDate.of(2025, 11, 19),
                PaymentDueDate.dueDate(LocalDate.of(2025, 11, 18), 1, Bundesland.BE));
    }

    @Test
    @DisplayName("A state code or a state name both resolve")
    void should_parse_bundesland_codes_and_names() {
        assertEquals(Bundesland.BE, Bundesland.parse("BE"));
        assertEquals(Bundesland.NW, Bundesland.parse("Nordrhein-Westfalen"));
        assertEquals(Bundesland.TH, Bundesland.parse("Thüringen"));
    }

    @Test
    @DisplayName("a missing invoice date is rejected")
    void should_reject_when_invoice_date_is_null() {
        var error =
                assertThrows(
                        IllegalArgumentException.class,
                        () -> PaymentDueDate.dueDate(null, 10, Bundesland.BE));

        assertTrue(error.getMessage().contains("Invoice date"));
    }

    @Test
    @DisplayName("a missing Bundesland is rejected")
    void should_reject_when_bundesland_is_null() {
        var error =
                assertThrows(
                        IllegalArgumentException.class,
                        () -> PaymentDueDate.dueDate(LocalDate.of(2025, 2, 9), 10, null));

        assertTrue(error.getMessage().contains("Bundesland"));
    }
}
