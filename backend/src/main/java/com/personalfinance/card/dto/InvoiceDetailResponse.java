package com.personalfinance.card.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.UUID;

import com.fasterxml.jackson.annotation.JsonFormat;

import com.personalfinance.card.model.Installment;
import com.personalfinance.card.model.InvoiceStatus;
import com.personalfinance.category.dto.CategoryResponse;

/** {@link InvoiceResponse} with the installments, by purchase date, description and number. */
public record InvoiceDetailResponse(
        UUID id,
        UUID cardId,
        String cardName,
        YearMonth dueMonth,
        LocalDate closingOn,
        LocalDate dueOn,
        LocalDate paidOn,
        @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal total,
        InvoiceStatus status,
        List<InvoiceInstallmentResponse> installments) {

    /** Installment {@code number} of {@code count}, as "2/3". */
    public record InvoiceInstallmentResponse(
            UUID purchaseId,
            String description,
            LocalDate purchasedOn,
            int number,
            int count,
            @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal amount,
            CategoryResponse category) {

        static InvoiceInstallmentResponse from(Installment installment) {
            var purchase = installment.getPurchase();
            return new InvoiceInstallmentResponse(purchase.getId(), purchase.getDescription(),
                    purchase.getPurchasedOn(), installment.getNumber(), purchase.getInstallmentCount(),
                    installment.getAmount(), CategoryResponse.from(purchase.getCategory()));
        }
    }

    public static InvoiceDetailResponse from(InvoiceResponse invoice, List<Installment> installments) {
        return new InvoiceDetailResponse(invoice.id(), invoice.cardId(), invoice.cardName(), invoice.dueMonth(),
                invoice.closingOn(), invoice.dueOn(), invoice.paidOn(), invoice.total(), invoice.status(),
                installments.stream().map(InvoiceInstallmentResponse::from).toList());
    }
}
