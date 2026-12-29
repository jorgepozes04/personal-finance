package com.personalfinance.card.dto;

import java.math.BigDecimal;
import java.util.UUID;

import com.fasterxml.jackson.annotation.JsonFormat;

import com.personalfinance.card.model.CreditCard;

public record CardResponse(
        UUID id,
        String name,
        @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal limit,
        @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal availableLimit,
        int closingDay,
        int dueDay,
        boolean archived,
        long version) {

    /** {@code availableLimit} is the limit minus the installments in unpaid invoices, computed in the database. */
    public static CardResponse from(CreditCard card, BigDecimal availableLimit) {
        return new CardResponse(card.getId(), card.getName(), card.getLimit(), availableLimit, card.getClosingDay(),
                card.getDueDay(), card.isArchived(), card.getVersion());
    }
}
