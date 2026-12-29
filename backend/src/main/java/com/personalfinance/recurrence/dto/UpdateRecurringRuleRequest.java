package com.personalfinance.recurrence.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import tools.jackson.databind.annotation.JsonDeserialize;

import com.personalfinance.category.validation.CategoryMessages;
import com.personalfinance.shared.validation.EmptyDateIsInvalid;
import com.personalfinance.shared.validation.FieldMessages;
import com.personalfinance.shared.validation.NoControlCharacters;
import com.personalfinance.shared.validation.SupportedDate;

/**
 * Without {@code endsOn} the rule has no end. The version is the one the form loaded: an edit from an older version is
 * refused.
 */
public record UpdateRecurringRuleRequest(
        @NotBlank(message = "Informe uma descrição.")
        @Size(max = 120, message = "A descrição deve ter no máximo 120 caracteres.")
        @NoControlCharacters
        String description,

        @NotNull(message = FieldMessages.AMOUNT)
        @DecimalMin(value = "0.01", message = FieldMessages.AMOUNT)
        @DecimalMax(value = "9999999999.99", message = FieldMessages.AMOUNT)
        @Digits(integer = 10, fraction = 2, message = FieldMessages.AMOUNT)
        BigDecimal amount,

        @NotNull(message = FieldMessages.DAY)
        @Min(value = 1, message = FieldMessages.DAY)
        @Max(value = 31, message = FieldMessages.DAY)
        Integer dayOfMonth,

        @NotNull(message = CategoryMessages.REQUIRED)
        UUID categoryId,

        @NotNull(message = FieldMessages.DATE)
        @SupportedDate
        LocalDate startsOn,

        @SupportedDate
        @JsonDeserialize(using = EmptyDateIsInvalid.class)
        LocalDate endsOn,

        @NotNull(message = FieldMessages.VERSION)
        Long version) {

    public UpdateRecurringRuleRequest {
        description = description == null ? null : description.strip();
    }
}
