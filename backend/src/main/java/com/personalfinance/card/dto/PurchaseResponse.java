package com.personalfinance.card.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.UUID;

import com.fasterxml.jackson.annotation.JsonFormat;

import com.personalfinance.card.model.CardPurchase;
import com.personalfinance.card.model.Installment;
import com.personalfinance.category.dto.CategoryResponse;

/** {@code locked}: some invoice of the purchase is paid, so it cannot be edited or deleted. */
public record PurchaseResponse(
        UUID id,
        UUID cardId,
        String description,
        @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal amount,
        int installmentCount,
        LocalDate purchasedOn,
        CategoryResponse category,
        boolean locked,
        List<PurchaseInstallmentResponse> installments,
        long version) {

    /** {@code dueMonth} is {@code yyyy-MM}, the month of the expense. */
    public record PurchaseInstallmentResponse(
            int number,
            @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal amount,
            UUID invoiceId,
            YearMonth dueMonth) {

        static PurchaseInstallmentResponse from(Installment installment) {
            return new PurchaseInstallmentResponse(installment.getNumber(), installment.getAmount(),
                    installment.getInvoice().getId(), installment.getInvoice().getDueMonth());
        }
    }

    public static PurchaseResponse from(CardPurchase purchase) {
        var installments = purchase.getInstallments();
        return new PurchaseResponse(purchase.getId(), purchase.getCardId(), purchase.getDescription(),
                purchase.getAmount(), purchase.getInstallmentCount(), purchase.getPurchasedOn(),
                CategoryResponse.from(purchase.getCategory()),
                installments.stream().anyMatch(i -> i.getInvoice().isPaid()),
                installments.stream().map(PurchaseInstallmentResponse::from).toList(), purchase.getVersion());
    }
}
