package com.personalfinance.transaction.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

import com.fasterxml.jackson.annotation.JsonFormat;

import com.personalfinance.category.dto.CategoryResponse;
import com.personalfinance.transaction.model.Transaction;
import com.personalfinance.transaction.model.TransactionStatus;

public record TransactionResponse(
        UUID id,
        String description,
        @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal amount,
        LocalDate dueOn,
        LocalDate settledOn,
        TransactionStatus status,
        CategoryResponse category,
        UUID ruleId,
        long version) {

    public static TransactionResponse from(Transaction transaction) {
        return new TransactionResponse(transaction.getId(), transaction.getDescription(), transaction.getAmount(),
                transaction.getDueOn(), transaction.getSettledOn(), transaction.getStatus(),
                CategoryResponse.from(transaction.getCategory()), transaction.getRuleId(),
                transaction.getVersion());
    }
}
