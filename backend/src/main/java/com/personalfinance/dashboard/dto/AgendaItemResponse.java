package com.personalfinance.dashboard.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

import com.fasterxml.jackson.annotation.JsonFormat;

import com.personalfinance.category.model.CategoryType;

/** A pending transaction or an unpaid invoice; for an invoice, the description is the card's name. */
public record AgendaItemResponse(
        AgendaKind kind,
        UUID id,
        String description,
        LocalDate dueOn,
        @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal amount,
        CategoryType type) {
}
