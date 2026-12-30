package com.personalfinance.card.dto;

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

import com.personalfinance.card.model.InstallmentPlan;
import com.personalfinance.card.validation.CardMessages;
import com.personalfinance.card.validation.PurchaseMessages;
import com.personalfinance.category.validation.CategoryMessages;
import com.personalfinance.shared.validation.FieldMessages;
import com.personalfinance.shared.validation.NoControlCharacters;
import com.personalfinance.shared.validation.SupportedDate;

/**
 * Editing replaces the installments. The version is the one the form loaded: an edit from an older version is
 * refused.
 */
public record UpdatePurchaseRequest(
        @NotNull(message = CardMessages.REQUIRED)
        UUID cardId,

        @NotBlank(message = "Informe uma descrição.")
        @Size(max = 120, message = "A descrição deve ter no máximo 120 caracteres.")
        @NoControlCharacters
        String description,

        @NotNull(message = FieldMessages.AMOUNT)
        @DecimalMin(value = "0.01", message = FieldMessages.AMOUNT)
        @DecimalMax(value = "9999999999.99", message = FieldMessages.AMOUNT)
        @Digits(integer = 10, fraction = 2, message = FieldMessages.AMOUNT)
        BigDecimal amount,

        @NotNull(message = PurchaseMessages.INSTALLMENT_COUNT)
        @Min(value = 1, message = PurchaseMessages.INSTALLMENT_COUNT)
        @Max(value = InstallmentPlan.MAX_INSTALLMENTS, message = PurchaseMessages.INSTALLMENT_COUNT)
        Integer installmentCount,

        @NotNull(message = FieldMessages.DATE)
        @SupportedDate
        LocalDate purchasedOn,

        @NotNull(message = CategoryMessages.REQUIRED)
        UUID categoryId,

        @NotNull(message = FieldMessages.VERSION)
        Long version) {

    public UpdatePurchaseRequest {
        description = description == null ? null : description.strip();
    }
}
