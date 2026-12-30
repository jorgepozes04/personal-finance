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

import com.personalfinance.category.validation.CategoryMessages;
import com.personalfinance.shared.validation.FieldMessages;
import com.personalfinance.shared.validation.NoControlCharacters;
import com.personalfinance.shared.validation.SupportedDate;

/**
 * Has no settlement: settling and undoing have their own endpoints, so an old form cannot undo a settlement. The
 * version is the one the form loaded: an edit from an older version is refused.
 */
public record UpdateTransactionRequest(
        @NotBlank(message = "Informe uma descrição.")
        @Size(max = 120, message = "A descrição deve ter no máximo 120 caracteres.")
        @NoControlCharacters
        String description,

        @NotNull(message = FieldMessages.AMOUNT)
        @DecimalMin(value = "0.01", message = FieldMessages.AMOUNT)
        @DecimalMax(value = "9999999999.99", message = FieldMessages.AMOUNT)
        @Digits(integer = 10, fraction = 2, message = FieldMessages.AMOUNT)
        BigDecimal amount,

        @NotNull(message = FieldMessages.DATE)
        @SupportedDate
        LocalDate dueOn,

        @NotNull(message = CategoryMessages.REQUIRED)
        UUID categoryId,

        @NotNull(message = FieldMessages.VERSION)
        Long version) {

    public UpdateTransactionRequest {
        description = description == null ? null : description.strip();
    }
}
