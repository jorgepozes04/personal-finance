package com.personalfinance.card.controller;

import java.time.YearMonth;
import java.util.List;
import java.util.UUID;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;

import com.personalfinance.auth.security.AuthenticatedUser;
import com.personalfinance.card.dto.InvoiceDetailResponse;
import com.personalfinance.card.dto.InvoiceResponse;
import com.personalfinance.card.dto.PaymentRequest;
import com.personalfinance.card.service.InvoiceService;
import com.personalfinance.shared.exception.UnreadableRequestException;
import com.personalfinance.shared.validation.SupportedDates;

@RestController
public class InvoiceController {

    private final InvoiceService service;

    public InvoiceController(InvoiceService service) {
        this.service = service;
    }

    @GetMapping("/api/cards/{cardId}/invoices")
    public List<InvoiceResponse> listCardInvoices(@AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable UUID cardId) {
        return service.listByCard(user.id(), cardId);
    }

    /** {@code month} is {@code yyyy-MM}, the due month. */
    @GetMapping("/api/invoices")
    public List<InvoiceResponse> listInvoices(@AuthenticationPrincipal AuthenticatedUser user,
            @RequestParam YearMonth month) {
        if (!SupportedDates.contains(month) || !SupportedDates.contains(month.atEndOfMonth())) {
            throw new UnreadableRequestException();
        }
        return service.listByMonth(user.id(), month);
    }

    @GetMapping("/api/invoices/{id}")
    public InvoiceDetailResponse getInvoice(@AuthenticationPrincipal AuthenticatedUser user, @PathVariable UUID id) {
        return service.get(user.id(), id);
    }

    /** Also answers 200 when the invoice is already paid: the new date replaces the old one. */
    @PutMapping("/api/invoices/{id}/payment")
    public InvoiceResponse payInvoice(@AuthenticationPrincipal AuthenticatedUser user, @PathVariable UUID id,
            @Valid @RequestBody PaymentRequest request) {
        return service.pay(user.id(), id, request.paidOn());
    }

    /** Changes nothing unless the invoice is paid. */
    @DeleteMapping("/api/invoices/{id}/payment")
    public InvoiceResponse unpayInvoice(@AuthenticationPrincipal AuthenticatedUser user, @PathVariable UUID id) {
        return service.unpay(user.id(), id);
    }
}
