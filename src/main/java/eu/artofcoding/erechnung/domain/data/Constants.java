package eu.artofcoding.erechnung.domain.data;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Date;

public final class Constants {

    public static final String UNIT_PIECE = "C62";

    private static final LocalDate TEN_DAYS_LATER = addWorkdays(LocalDate.now(), 10);

    public static final Date TEN_WORKDAYS_LATER_ASDATE = Date.from(TEN_DAYS_LATER.atStartOfDay(ZoneId.systemDefault()).toInstant());

    private Constants() {
        throw new AssertionError();
    }

    private static LocalDate addWorkdays(LocalDate startDate, int workdays) {
        LocalDate date = startDate;
        int addedDays = 0;
        while (addedDays < workdays) {
            date = date.plusDays(1);
            if (!(date.getDayOfWeek() == DayOfWeek.SATURDAY || date.getDayOfWeek() == DayOfWeek.SUNDAY)) {
                addedDays++;
            }
        }
        return date;
    }

}
