package com.personalfinance.transaction.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import tools.jackson.databind.annotation.JsonDeserialize;

import com.personalfinance.shared.validation.NoControlCharacters;
import com.personalfinance.transaction.validation.EmptyDateIsInvalid;
import com.personalfinance.transaction.validation.SupportedDate;
import com.personalfinance.transaction.validation.TransactionMessages;

public record CreateTransactionRequest(
        @NotBlank(message = "Informe uma descrição.")
        @Size(max = 120, message = "A descrição deve ter no máximo 120 caracteres.")
        @NoControlCharacters
        String description,

        @NotNull(message = TransactionMessages.AMOUNT)
        @DecimalMin(value = "0.01", message = TransactionMessages.AMOUNT)
        @DecimalMax(value = "9999999999.99", message = TransactionMessages.AMOUNT)
        @Digits(integer = 10, fraction = 2, message = TransactionMessages.AMOUNT)
        BigDecimal amount,

        @NotNull(message = TransactionMessages.DATE)
        @SupportedDate
        LocalDate dueOn,

        @NotNull(message = TransactionMessages.CATEGORY)
        UUID categoryId,

        @SupportedDate
        @JsonDeserialize(using = EmptyDateIsInvalid.class)
        LocalDate settledOn) {

    public CreateTransactionRequest {
        description = description == null ? null : description.strip();
    }
}
