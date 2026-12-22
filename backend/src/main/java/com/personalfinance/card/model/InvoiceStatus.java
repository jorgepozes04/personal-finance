package com.personalfinance.card.model;

import java.time.LocalDate;

/** Where an invoice stands on a given day, the day in the application's time zone. */
public enum InvoiceStatus {

    /** Before the closing date: it still receives purchases. */
    OPEN,
    /** Closed, unpaid, not yet past the due date. */
    CLOSED,
    /** Closed, unpaid, after the due date. */
    OVERDUE,
    PAID;

    public static InvoiceStatus of(Invoice invoice, LocalDate today) {
        if (today.isBefore(invoice.getClosingOn())) {
            return OPEN;
        }
        if (invoice.isPaid()) {
            return PAID;
        }
        return today.isAfter(invoice.getDueOn()) ? OVERDUE : CLOSED;
    }
}
