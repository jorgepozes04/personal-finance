package com.personalfinance.transaction.controller;

import java.time.YearMonth;
import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;

import com.personalfinance.auth.security.AuthenticatedUser;
import com.personalfinance.shared.exception.UnreadableRequestException;
import com.personalfinance.shared.validation.SupportedDates;
import com.personalfinance.transaction.dto.CreateTransactionRequest;
import com.personalfinance.transaction.dto.SettlementRequest;
import com.personalfinance.transaction.dto.TransactionResponse;
import com.personalfinance.transaction.dto.UpdateTransactionRequest;
import com.personalfinance.transaction.service.TransactionService;

@RestController
@RequestMapping("/api/transactions")
public class TransactionController {

    private final TransactionService service;

    public TransactionController(TransactionService service) {
        this.service = service;
    }

    /** {@code month} is {@code yyyy-MM}, filtered by due date. */
    @GetMapping
    public List<TransactionResponse> listTransactions(@AuthenticationPrincipal AuthenticatedUser user,
            @RequestParam YearMonth month) {
        if (!SupportedDates.contains(month) || !SupportedDates.contains(month.atEndOfMonth())) {
            throw new UnreadableRequestException();
        }
        return service.list(user.id(), month).stream().map(TransactionResponse::from).toList();
    }

    @GetMapping("/{id}")
    public TransactionResponse getTransaction(@AuthenticationPrincipal AuthenticatedUser user, @PathVariable UUID id) {
        return TransactionResponse.from(service.get(user.id(), id));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public TransactionResponse createTransaction(@AuthenticationPrincipal AuthenticatedUser user,
            @Valid @RequestBody CreateTransactionRequest request) {
        return TransactionResponse.from(service.create(user.id(), request));
    }

    @PutMapping("/{id}")
    public TransactionResponse updateTransaction(@AuthenticationPrincipal AuthenticatedUser user, @PathVariable UUID id,
            @Valid @RequestBody UpdateTransactionRequest request) {
        return TransactionResponse.from(service.update(user.id(), id, request));
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteTransaction(@AuthenticationPrincipal AuthenticatedUser user, @PathVariable UUID id) {
        service.delete(user.id(), id);
    }

    @PutMapping("/{id}/settlement")
    public TransactionResponse settleTransaction(@AuthenticationPrincipal AuthenticatedUser user, @PathVariable UUID id,
            @Valid @RequestBody SettlementRequest request) {
        return TransactionResponse.from(service.settle(user.id(), id, request.settledOn()));
    }

    /** Changes nothing unless the transaction is settled, so a skipped one stays skipped. */
    @DeleteMapping("/{id}/settlement")
    public TransactionResponse unsettleTransaction(@AuthenticationPrincipal AuthenticatedUser user, @PathVariable UUID id) {
        return TransactionResponse.from(service.unsettle(user.id(), id));
    }

    /** Also answers 200 when the occurrence is already skipped. */
    @PutMapping("/{id}/skip")
    public TransactionResponse skipTransaction(@AuthenticationPrincipal AuthenticatedUser user, @PathVariable UUID id) {
        return TransactionResponse.from(service.skip(user.id(), id));
    }

    /** Changes nothing unless the transaction is skipped. */
    @DeleteMapping("/{id}/skip")
    public TransactionResponse reactivateTransaction(@AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable UUID id) {
        return TransactionResponse.from(service.unskip(user.id(), id));
    }
}
