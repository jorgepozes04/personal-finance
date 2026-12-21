package com.personalfinance.transaction.validation;

import java.time.LocalDate;
import java.time.YearMonth;

/** The range of dates and months the application accepts. Outside it a typo, such as year 0202, would hide data. */
public final class SupportedDates {

    public static final LocalDate FIRST = LocalDate.of(2000, 1, 1);
    public static final LocalDate LAST = LocalDate.of(2100, 12, 31);

    private SupportedDates() {
    }

    public static boolean contains(LocalDate date) {
        return !date.isBefore(FIRST) && !date.isAfter(LAST);
    }

    public static boolean contains(YearMonth month) {
        return contains(month.atDay(1));
    }
}
