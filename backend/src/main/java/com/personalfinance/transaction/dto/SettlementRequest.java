package com.personalfinance.transaction.dto;

import java.time.LocalDate;

import jakarta.validation.constraints.NotNull;

import com.personalfinance.shared.validation.FieldMessages;
import com.personalfinance.shared.validation.SupportedDate;

public record SettlementRequest(
        @NotNull(message = FieldMessages.DATE)
        @SupportedDate
        LocalDate settledOn) {
}
