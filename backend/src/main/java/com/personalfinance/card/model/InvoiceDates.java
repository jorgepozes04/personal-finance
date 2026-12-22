package com.personalfinance.card.model;

import java.time.LocalDate;
import java.time.YearMonth;

/** The date math of invoices, on plain days so that a card and an installment plan share it. */
public final class InvoiceDates {

    private InvoiceDates() {
    }

    /** The closing day in the month, or its last day when the month is shorter. */
    public static LocalDate closingOn(int closingDay, YearMonth month) {
        return month.atDay(Math.min(closingDay, month.lengthOfMonth()));
    }

    /**
     * The due date of the invoice that closes on {@code closingOn}: in the same month when the due day is after the
     * closing day, otherwise in the following one. Short months give their last day.
     */
    public static LocalDate dueOnAfterClosing(int closingDay, int dueDay, LocalDate closingOn) {
        var month = YearMonth.from(closingOn);
        if (dueDay <= closingDay) {
            month = month.plusMonths(1);
        }
        return month.atDay(Math.min(dueDay, month.lengthOfMonth()));
    }
}
