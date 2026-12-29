package com.personalfinance.card.dto;

import java.math.BigDecimal;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import com.personalfinance.shared.validation.FieldMessages;
import com.personalfinance.shared.validation.NoControlCharacters;

public record UpdateCardRequest(
        @NotBlank(message = "Informe um nome.")
        @Size(max = 60, message = "O nome deve ter no máximo 60 caracteres.")
        @NoControlCharacters
        String name,

        @NotNull(message = FieldMessages.AMOUNT)
        @DecimalMin(value = "0.01", message = FieldMessages.AMOUNT)
        @DecimalMax(value = "9999999999.99", message = FieldMessages.AMOUNT)
        @Digits(integer = 10, fraction = 2, message = FieldMessages.AMOUNT)
        BigDecimal limit,

        @NotNull(message = FieldMessages.DAY)
        @Min(value = 1, message = FieldMessages.DAY)
        @Max(value = 31, message = FieldMessages.DAY)
        Integer closingDay,

        @NotNull(message = FieldMessages.DAY)
        @Min(value = 1, message = FieldMessages.DAY)
        @Max(value = 31, message = FieldMessages.DAY)
        Integer dueDay,

        @NotNull(message = "Informe se o cartão está arquivado.")
        Boolean archived,

        @NotNull(message = FieldMessages.VERSION)
        Long version) {

    public UpdateCardRequest {
        name = name == null ? null : name.strip();
    }
}
