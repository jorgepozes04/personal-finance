package com.personalfinance.card.model;

import java.math.BigDecimal;

/** An invoice with its card's name and the sum of its installments, summed in the database. */
public record InvoiceSummary(Invoice invoice, String cardName, BigDecimal total) {

    public InvoiceSummary {
        total = total.setScale(2);
    }
}
