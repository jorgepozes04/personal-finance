package com.personalfinance.transaction;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.personalfinance.category.CategoryResponse;

public record TransactionResponse(
        UUID id,
        String description,
        @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal amount,
        LocalDate dueOn,
        LocalDate settledOn,
        TransactionStatus status,
        CategoryResponse category) {

    public static TransactionResponse from(Transaction transaction) {
        return new TransactionResponse(transaction.getId(), transaction.getDescription(), transaction.getAmount(),
                transaction.getDueOn(), transaction.getSettledOn(), transaction.getStatus(),
                CategoryResponse.from(transaction.getCategory()));
    }
}
