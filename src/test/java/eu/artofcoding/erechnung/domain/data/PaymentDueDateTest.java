package eu.artofcoding.erechnung.domain.data;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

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
        assertEquals(LocalDate.of(2025, 2, 19), PaymentDueDate.dueDate(LocalDate.of(2025, 2, 9), 10));
    }

    @Test
    @DisplayName("A due date on Labour Day moves to the next business day")
    void should_hop_over_labour_day() {
        assertEquals(LocalDate.of(2025, 5, 2), PaymentDueDate.dueDate(LocalDate.of(2025, 4, 30), 1));
    }

    @Test
    @DisplayName("A due date on Saturday moves past the weekend")
    void should_hop_over_the_weekend() {
        assertEquals(LocalDate.of(2025, 2, 10), PaymentDueDate.dueDate(LocalDate.of(2025, 2, 7), 1));
    }

    @Test
    @DisplayName("Christmas 2025 moves past both holidays and the weekend")
    void should_hop_over_christmas_and_the_weekend() {
        assertEquals(LocalDate.of(2025, 12, 29), PaymentDueDate.dueDate(LocalDate.of(2025, 12, 20), 5));
    }

    @Test
    @DisplayName("Good Friday 2025 moves past Easter Monday")
    void should_hop_over_easter() {
        assertEquals(LocalDate.of(2025, 4, 22), PaymentDueDate.dueDate(LocalDate.of(2025, 4, 16), 2));
        assertTrue(PaymentDueDate.isFederalHoliday(LocalDate.of(2025, 4, 18)));
        assertFalse(PaymentDueDate.isFederalHoliday(LocalDate.of(2025, 4, 22)));
    }

}
