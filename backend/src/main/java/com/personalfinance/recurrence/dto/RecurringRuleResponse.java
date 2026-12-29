package com.personalfinance.recurrence.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

import com.fasterxml.jackson.annotation.JsonFormat;

import com.personalfinance.category.dto.CategoryResponse;
import com.personalfinance.recurrence.model.RecurringRule;

public record RecurringRuleResponse(
        UUID id,
        String description,
        @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal amount,
        int dayOfMonth,
        LocalDate startsOn,
        LocalDate endsOn,
        CategoryResponse category,
        long version) {

    public static RecurringRuleResponse from(RecurringRule rule) {
        return new RecurringRuleResponse(rule.getId(), rule.getDescription(), rule.getAmount(), rule.getDayOfMonth(),
                rule.getStartsOn(), rule.getEndsOn(), CategoryResponse.from(rule.getCategory()), rule.getVersion());
    }
}
