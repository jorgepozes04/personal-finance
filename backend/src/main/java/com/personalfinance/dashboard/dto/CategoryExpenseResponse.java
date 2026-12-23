package com.personalfinance.dashboard.dto;

import java.math.BigDecimal;
import java.util.UUID;

import com.fasterxml.jackson.annotation.JsonFormat;

/** What a month spends in one category, with the category's name and color, archived or not. */
public record CategoryExpenseResponse(
        UUID categoryId,
        String name,
        String color,
        @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal amount) {
}
