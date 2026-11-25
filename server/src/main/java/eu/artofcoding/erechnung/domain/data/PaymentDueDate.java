package eu.artofcoding.erechnung.domain.data;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Date;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.Set;

/**
 * Payment due date from the customer term {@code ZBED_TAGE}. The term is a number of calendar days
 * after the invoice date. If that day is a Saturday, Sunday, or a public holiday in the tenant's
 * Bundesland, the due date moves forward to the next business day. Only holidays that apply to the
 * whole state are included. Mariä Himmelfahrt in Bavaria and Fronleichnam in parts of Saxony and
 * Thuringia stay out, because those depend on the municipality.
 */
public final class PaymentDueDate {

    private static final Set<Bundesland> EPIPHANY =
            EnumSet.of(Bundesland.BW, Bundesland.BY, Bundesland.ST);

    private static final Set<Bundesland> CORPUS_CHRISTI =
            EnumSet.of(
                    Bundesland.BW,
                    Bundesland.BY,
                    Bundesland.HE,
                    Bundesland.NW,
                    Bundesland.RP,
                    Bundesland.SL);

    private static final Set<Bundesland> REFORMATION_DAY =
            EnumSet.of(
                    Bundesland.BB,
                    Bundesland.HB,
                    Bundesland.HH,
                    Bundesland.MV,
                    Bundesland.NI,
                    Bundesland.SN,
                    Bundesland.ST,
                    Bundesland.SH,
                    Bundesland.TH);

    private static final Set<Bundesland> ALL_SAINTS =
            EnumSet.of(Bundesland.BW, Bundesland.BY, Bundesland.NW, Bundesland.RP, Bundesland.SL);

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
                throw new IllegalArgumentException(
                        "ZBED_TAGE must be a whole number of days: " + rawDays);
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

    public static LocalDate dueDate(LocalDate invoiceDate, int calendarDays, Bundesland state) {
        if (invoiceDate == null) {
            throw new IllegalArgumentException("Invoice date is required");
        }
        if (state == null) {
            throw new IllegalArgumentException("Bundesland is required");
        }
        var due = invoiceDate.plusDays(calendarDays);
        while (isNonBusinessDay(due, state)) {
            due = due.plusDays(1);
        }
        return due;
    }

    public static Date toDate(LocalDate date) {
        return Date.from(date.atStartOfDay(ZoneId.systemDefault()).toInstant());
    }

    static boolean isNonBusinessDay(LocalDate date, Bundesland state) {
        var day = date.getDayOfWeek();
        return day == DayOfWeek.SATURDAY || day == DayOfWeek.SUNDAY || isPublicHoliday(date, state);
    }

    static boolean isPublicHoliday(LocalDate date, Bundesland state) {
        return publicHolidays(date.getYear(), state).contains(date);
    }

    static Set<LocalDate> publicHolidays(int year, Bundesland state) {
        if (state == null) {
            throw new IllegalArgumentException("Bundesland is required");
        }
        var holidays = new HashSet<>(federalHolidays(year));
        if (EPIPHANY.contains(state)) {
            holidays.add(LocalDate.of(year, 1, 6));
        }
        if ((state == Bundesland.BE && year >= 2019) || (state == Bundesland.MV && year >= 2023)) {
            holidays.add(LocalDate.of(year, 3, 8));
        }
        if (CORPUS_CHRISTI.contains(state)) {
            holidays.add(easterSunday(year).plusDays(60));
        }
        if (state == Bundesland.SL) {
            holidays.add(LocalDate.of(year, 8, 15));
        }
        if (state == Bundesland.TH && year >= 2019) {
            holidays.add(LocalDate.of(year, 9, 20));
        }
        if (REFORMATION_DAY.contains(state)) {
            holidays.add(LocalDate.of(year, 10, 31));
        }
        if (ALL_SAINTS.contains(state)) {
            holidays.add(LocalDate.of(year, 11, 1));
        }
        if (state == Bundesland.SN) {
            holidays.add(dayOfRepentance(year));
        }
        return holidays;
    }

    /** Buß- und Bettag, the Wednesday before 23 November. A public holiday in Saxony. */
    static LocalDate dayOfRepentance(int year) {
        var november23 = LocalDate.of(year, 11, 23);
        var daysBack =
                (november23.getDayOfWeek().getValue() - DayOfWeek.WEDNESDAY.getValue() + 7) % 7;
        if (daysBack == 0) {
            daysBack = 7;
        }
        return november23.minusDays(daysBack);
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
                LocalDate.of(year, 12, 26));
    }

    /** Anonymous Gregorian computus. Returns Easter Sunday for the given year. */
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
