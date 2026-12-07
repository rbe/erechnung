package eu.artofcoding.erechnung.domain.numbering;

// id: ADR-0011

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class NumberRangeTest {

    private static final NumberRangeKey KEY = new NumberRangeKey(1, 1);

    @Test
    @DisplayName("a number has the form MNNZZZZ with four running digits and leading zeros")
    void should_write_tenant_range_and_four_running_digits_when_the_number_is_shown() {
        assertEquals("1010001", new InvoiceNumber(1, 1, 1).toString());
        assertEquals("9990042", new InvoiceNumber(9, 99, 42).toString());
        assertEquals("3000999", new InvoiceNumber(3, 0, 999).toString());
    }

    @Test
    @DisplayName("the running number grows to five digits after 9999")
    void should_give_five_running_digits_when_the_range_passed_9999() {
        var range = NumberRange.of(KEY, 9999, List.of(), List.of());

        assertEquals("10110000", range.next().toString());
        assertEquals(new InvoiceNumber(1, 1, 10000), InvoiceNumber.parse("10110000"));
    }

    @Test
    @DisplayName("parse reads tenant, range, and running number of the text form")
    void should_read_the_parts_when_the_text_has_the_form() {
        assertEquals(new InvoiceNumber(2, 34, 5), InvoiceNumber.parse("2340005"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "0010001", "101001", "1010000", "10100001", "1a10001", "1010001x"})
    @DisplayName("parse refuses a text that is not the canonical form")
    void should_refuse_the_text_when_it_is_not_the_canonical_form(String text) {
        assertThrows(InvoiceNumberException.class, () -> InvoiceNumber.parse(text));
    }

    @Test
    @DisplayName("a tenant outside 1 to 9 or a range outside 0 to 99 is refused")
    void should_refuse_the_key_when_tenant_or_range_is_out_of_bounds() {
        assertThrows(InvoiceNumberException.class, () -> new NumberRangeKey(0, 1));
        assertThrows(InvoiceNumberException.class, () -> new NumberRangeKey(10, 1));
        assertThrows(InvoiceNumberException.class, () -> new NumberRangeKey(1, -1));
        assertThrows(InvoiceNumberException.class, () -> new NumberRangeKey(1, 100));
    }

    @Test
    @DisplayName("each issue gives the next running number")
    void should_give_consecutive_numbers_when_numbers_are_issued() {
        var first = NumberRange.empty(KEY);
        var second = first.issue();

        assertEquals("1010001", first.next().toString());
        assertEquals("1010002", second.next().toString());
        assertEquals(1, second.last());
    }

    @Test
    @DisplayName("deleting the last number gives it again")
    void should_free_the_number_when_the_last_number_is_deleted() {
        var range = NumberRange.of(KEY, 7, List.of(), List.of());

        var after = range.delete(new InvoiceNumber(1, 1, 7));

        assertEquals("1010007", after.next().toString());
        assertEquals(List.of(), after.deleted());
    }

    @Test
    @DisplayName("deleting a number before the last leaves a gap that is never given again")
    void should_keep_a_gap_when_a_number_before_the_last_is_deleted() {
        var range = NumberRange.of(KEY, 7, List.of(), List.of());

        var after = range.delete(new InvoiceNumber(1, 1, 3));

        assertEquals("1010008", after.next().toString());
        assertEquals(List.of(3L), after.deleted());
        assertThrows(
                UnknownInvoiceNumberException.class,
                () -> after.markSent(new InvoiceNumber(1, 1, 3)));
    }

    @Test
    @DisplayName("deleting the last number also frees the deleted numbers directly before it")
    void should_free_trailing_gaps_when_the_last_number_is_deleted() {
        var range = NumberRange.of(KEY, 7, List.of(), List.of(3L, 6L));

        var after = range.delete(new InvoiceNumber(1, 1, 7));

        assertEquals("1010006", after.next().toString());
        assertEquals(List.of(3L), after.deleted());
    }

    @Test
    @DisplayName("a sent number cannot be deleted, and a second mark changes nothing")
    void should_refuse_the_delete_when_the_number_was_sent() {
        var number = new InvoiceNumber(1, 1, 2);
        var range = NumberRange.of(KEY, 2, List.of(), List.of()).markSent(number).markSent(number);

        assertEquals(List.of(2L), range.sent());
        assertThrows(SentInvoiceNumberException.class, () -> range.delete(number));
    }

    @Test
    @DisplayName("a number that was not given, or of another range, is unknown")
    void should_refuse_the_number_when_it_was_not_given() {
        var range = NumberRange.of(KEY, 2, List.of(), List.of());

        assertThrows(
                UnknownInvoiceNumberException.class,
                () -> range.markSent(new InvoiceNumber(1, 1, 3)));
        assertThrows(
                UnknownInvoiceNumberException.class,
                () -> range.delete(new InvoiceNumber(1, 2, 1)));
    }
}
