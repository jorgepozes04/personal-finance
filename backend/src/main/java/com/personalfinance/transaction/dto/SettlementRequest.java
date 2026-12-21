package com.personalfinance.transaction.dto;

import java.time.LocalDate;

import jakarta.validation.constraints.NotNull;

import com.personalfinance.transaction.validation.SupportedDate;
import com.personalfinance.transaction.validation.TransactionMessages;

public record SettlementRequest(
        @NotNull(message = TransactionMessages.DATE)
        @SupportedDate
        LocalDate settledOn) {
}
