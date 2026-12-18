package com.personalfinance.transaction;

import java.time.LocalDate;

import jakarta.validation.constraints.NotNull;

public record SettlementRequest(
        @NotNull(message = TransactionMessages.DATE)
        @SupportedDate
        LocalDate settledOn) {
}
