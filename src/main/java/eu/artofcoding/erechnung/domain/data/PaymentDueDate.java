package eu.artofcoding.erechnung.domain.data;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Date;
import java.util.Set;

/**
 * Payment due date from the customer term {@code ZBED_TAGE}.
 * The term is a number of calendar days after the invoice date. If that day is a
 * Saturday, Sunday, or a nationwide German public holiday, the due date moves
 * forward to the next business day. State holidays are not applied: the workbook
 * does not name a Bundesland.
 */
public final class PaymentDueDate {

    private PaymentDueDate() {
        throw new AssertionError();
    }

    public static int parseDays(String rawDays) {
        if (rawDays == null || rawDays.isBlank()) {
            throw new IllegalArgumentException("ZBED_TAGE is empty");
        }
        try {
            var days = new BigDecimal(rawDays.trim().replace(',', '.'));
            if (days.stripTrailingZeros().scale() > 0) {
                throw new IllegalArgumentException("ZBED_TAGE must be a whole number of days: " + rawDays);
            }
            var value = days.intValueExact();
            if (value < 0) {
                throw new IllegalArgumentException("ZBED_TAGE must not be negative: " + rawDays);
            }
            return value;
        } catch (NumberFormatException | ArithmeticException e) {
            throw new IllegalArgumentException("ZBED_TAGE is not a number: " + rawDays, e);
        }
    }

    public static LocalDate dueDate(LocalDate invoiceDate, int calendarDays) {
        var due = invoiceDate.plusDays(calendarDays);
        while (isNonBusinessDay(due)) {
            due = due.plusDays(1);
        }
        return due;
    }

    public static Date toDate(LocalDate date) {
        return Date.from(date.atStartOfDay(ZoneId.systemDefault()).toInstant());
    }

    static boolean isNonBusinessDay(LocalDate date) {
        var day = date.getDayOfWeek();
        return day == DayOfWeek.SATURDAY || day == DayOfWeek.SUNDAY || isFederalHoliday(date);
    }

    static boolean isFederalHoliday(LocalDate date) {
        return federalHolidays(date.getYear()).contains(date);
    }

    static Set<LocalDate> federalHolidays(int year) {
        var easter = easterSunday(year);
        return Set.of(
                LocalDate.of(year, 1, 1),
                easter.minusDays(2),
                easter.plusDays(1),
                LocalDate.of(year, 5, 1),
                easter.plusDays(39),
                easter.plusDays(50),
                LocalDate.of(year, 10, 3),
                LocalDate.of(year, 12, 25),
                LocalDate.of(year, 12, 26)
        );
    }

    /**
     * Anonymous Gregorian computus. Returns Easter Sunday for the given year.
     */
    static LocalDate easterSunday(int year) {
        int a = year % 19;
        int b = year / 100;
        int c = year % 100;
        int d = b / 4;
        int e = b % 4;
        int f = (b + 8) / 25;
        int g = (b - f + 1) / 3;
        int h = (19 * a + b - d - g + 15) % 30;
        int i = c / 4;
        int k = c % 4;
        int l = (32 + 2 * e + 2 * i - h - k) % 7;
        int m = (a + 11 * h + 22 * l) / 451;
        int month = (h + l - 7 * m + 114) / 31;
        int day = ((h + l - 7 * m + 114) % 31) + 1;
        return LocalDate.of(year, month, day);
    }

}
