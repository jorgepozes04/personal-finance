package com.personalfinance.card.dto;

import java.time.LocalDate;

import jakarta.validation.constraints.NotNull;

import com.personalfinance.shared.validation.FieldMessages;
import com.personalfinance.shared.validation.SupportedDate;

/** Paying again replaces the date. The service refuses a date in the future. */
public record PaymentRequest(
        @NotNull(message = FieldMessages.DATE)
        @SupportedDate
        LocalDate paidOn) {
}
