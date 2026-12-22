package com.personalfinance.card.model;

import java.math.BigDecimal;

/** A card with its available limit, read together in one query. */
public record CardSummary(CreditCard card, BigDecimal availableLimit) {
}
