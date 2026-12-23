package com.personalfinance.card.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.UUID;

import com.fasterxml.jackson.annotation.JsonFormat;

import com.personalfinance.card.model.InvoiceStatus;
import com.personalfinance.card.model.InvoiceSummary;

/** {@code dueMonth} is {@code yyyy-MM}, the month of the expense; {@code paidOn} is null while unpaid. */
public record InvoiceResponse(
        UUID id,
        UUID cardId,
        String cardName,
        YearMonth dueMonth,
        LocalDate closingOn,
        LocalDate dueOn,
        LocalDate paidOn,
        @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal total,
        InvoiceStatus status) {

    /** {@code today} is the date in the application's time zone. */
    public static InvoiceResponse from(InvoiceSummary summary, LocalDate today) {
        var invoice = summary.invoice();
        return new InvoiceResponse(invoice.getId(), invoice.getCardId(), summary.cardName(), invoice.getDueMonth(),
                invoice.getClosingOn(), invoice.getDueOn(), invoice.getPaidOn(), summary.total(),
                InvoiceStatus.of(invoice, today));
    }
}
